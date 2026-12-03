package org.settingsplus.core;

import java.util.ArrayList;
import java.util.List;

/** A titled list of rows. Pages can contain links to sub-pages. */
public final class Page {
    public final String id, title;
    public String intro;
    public final List<Item> items = new ArrayList<>();

    public Page(String id, String title) { this.id = id; this.title = title; }

    public Page intro(String s) { intro = s; return this; }
    public Item add(Item i) { items.add(i); return i; }
}
