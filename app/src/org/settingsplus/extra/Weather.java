package org.settingsplus.extra;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;
import org.settingsplus.core.Catalog;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;

/**
 * Outdoor temperature for a city of your choice, from Open-Meteo (MET Norway as a fallback). No account,
 * no key; only the city's coordinates are sent. Off until a city is set.
 */
public final class Weather {
    private Weather() { }

    private static final String PREFS = "weather";
    private static final String UA = "SettingsPlus-weather/1.0";
    private static final long MAX_AGE_MS = 30 * 60 * 1000L;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public static Page page() {
        Page p = new Page("weather", "Weather");
        p.intro("Outdoor temperature from Open-Meteo. Only the city's position is sent; nothing else.");
        Item city = new Item("weather_city", Item.Type.TEXT, "City");
        city.text = new Item.Text() {
            public String get(Context c) { return prefs(c).getString("city", ""); }
            public String set(Context c, String v) { return setCity(c, v); }
        };
        p.add(city);
        Item now = new Item("weather_now", Item.Type.INFO, "Now");
        now.info = new Item.Info() { public String text(Context c) { return current(c, false); } };
        p.add(now);
        p.add(Catalog.action("weather_refresh", "Refresh", new Item.Action() {
            public String run(Context c) { return current(c, true); }
        }));
        return p;
    }

    /** Looks the city up and stores its coordinates. Returns an error text or null. */
    static String setCity(Context c, String name) {
        name = name == null ? "" : name.trim();
        if (name.length() == 0) { prefs(c).edit().clear().apply(); return null; }
        try {
            JSONObject o = new JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name="
                + URLEncoder.encode(name, "UTF-8")));
            JSONArray r = o.optJSONArray("results");
            if (r == null || r.length() == 0) return "City not found.";
            JSONObject f = r.getJSONObject(0);
            String label = f.optString("name", name) + (f.has("country_code") ? ", " + f.optString("country_code") : "");
            prefs(c).edit().putString("city", label)
                .putString("lat", String.format(Locale.ROOT, "%.4f", f.getDouble("latitude")))
                .putString("lon", String.format(Locale.ROOT, "%.4f", f.getDouble("longitude")))
                .remove("temp").remove("at").apply();
            return null;
        } catch (Exception e) { return "City lookup failed (no internet?)"; }
    }

    /** "12 °C · cloudy · updated 10:05", fetched at most every 30 min unless {@code force}. */
    public static String current(Context c, boolean force) {
        SharedPreferences p = prefs(c);
        String lat = p.getString("lat", null), lon = p.getString("lon", null);
        if (lat == null || lon == null) return "Set a city first";
        long at = p.getLong("at", 0);
        if (force || System.currentTimeMillis() - at > MAX_AGE_MS) {
            String err = refresh(c, lat, lon);
            if (err != null && p.getLong("at", 0) == 0) return err;
        }
        return p.getString("temp", "—") + " °C · " + p.getString("sky", "") + " · updated "
            + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(p.getLong("at", 0)));
    }

    private static String refresh(Context c, String lat, String lon) {
        try {
            JSONObject cur = new JSONObject(get("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                + "&current=temperature_2m,weather_code&temperature_unit=celsius")).getJSONObject("current");
            store(c, cur.getDouble("temperature_2m"), sky(cur.optInt("weather_code", -1)));
            return null;
        } catch (Exception e) {
            try {
                JSONObject first = new JSONObject(get("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=" + lat + "&lon=" + lon))
                    .getJSONObject("properties").getJSONArray("timeseries").getJSONObject(0).getJSONObject("data");
                double t = first.getJSONObject("instant").getJSONObject("details").getDouble("air_temperature");
                String sym = first.has("next_1_hours") ? first.getJSONObject("next_1_hours").getJSONObject("summary").optString("symbol_code") : "";
                store(c, t, metSky(sym));
                return null;
            } catch (Exception e2) { return "Weather unavailable"; }
        }
    }

    private static void store(Context c, double t, String sky) {
        prefs(c).edit().putString("temp", String.valueOf(Math.round(t))).putString("sky", sky)
            .putLong("at", System.currentTimeMillis()).apply();
    }

    /** WMO weather code → short English text (pure, unit-tested). */
    public static String sky(int code) {
        if (code == 0) return "clear";
        if (code <= 2) return "partly cloudy";
        if (code == 3) return "cloudy";
        if (code == 45 || code == 48) return "fog";
        if (code >= 51 && code <= 57) return "drizzle";
        if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) return "rain";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "snow";
        if (code >= 95) return "thunderstorm";
        return "";
    }

    static String metSky(String s) {
        if (s == null) return "";
        if (s.startsWith("clearsky") || s.startsWith("fair")) return "clear";
        if (s.startsWith("partlycloudy")) return "partly cloudy";
        if (s.contains("thunder")) return "thunderstorm";
        if (s.contains("sleet")) return "sleet";
        if (s.contains("snow")) return "snow";
        if (s.contains("rain")) return "rain";
        if (s.startsWith("fog")) return "fog";
        if (s.startsWith("cloudy")) return "cloudy";
        return "";
    }

    private static String get(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000); h.setReadTimeout(8000);
        h.setRequestProperty("User-Agent", UA);
        h.setRequestProperty("Accept", "application/json");
        try {
            if (h.getResponseCode() != 200) throw new Exception("HTTP " + h.getResponseCode());
            InputStream in = h.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) >= 0; ) { out.write(b, 0, n); if (out.size() > 512 * 1024) throw new Exception("response too large"); }
            return out.toString("UTF-8");
        } finally { h.disconnect(); }
    }
}
