package org.settingsplus.transfer;

/** The page the phone opens (self-contained: no external scripts, fonts or images). */
final class Page {
    private Page() { }

    static String html() {
        return "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
            + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Send to projector</title><style>"
            + "body{font-family:system-ui,sans-serif;margin:0;padding:20px;background:#f4f4f5;color:#18181b}"
            + "@media(prefers-color-scheme:dark){body{background:#18181b;color:#f4f4f5}.card{background:#27272a!important}textarea{background:#18181b;color:#f4f4f5}}"
            + "h1{font-size:22px;margin:0 0 16px}.card{background:#fff;border-radius:14px;padding:16px;margin-bottom:16px}"
            + "label{display:block;font-weight:600;margin-bottom:8px}button,.pick{display:block;width:100%;box-sizing:border-box;padding:14px;"
            + "border:0;border-radius:10px;background:#2563eb;color:#fff;font-size:17px;text-align:center;margin-top:10px}"
            + "textarea{width:100%;box-sizing:border-box;min-height:110px;font-size:16px;border-radius:10px;border:1px solid #a1a1aa;padding:10px}"
            + "progress{width:100%;height:14px;margin-top:10px}#log{font-size:15px;white-space:pre-wrap;word-break:break-word}"
            + "input[type=file]{display:none}</style></head><body><h1>Send to the projector</h1>"
            + "<div class=\"card\"><label>Files</label><input id=\"f\" type=\"file\" multiple>"
            + "<label class=\"pick\" for=\"f\">Choose photos, videos or files</label><progress id=\"p\" max=\"1\" value=\"0\" hidden></progress>"
            + "<div style=\"font-size:13px;opacity:.7;margin-top:8px\">Saved in Download/SettingsPlus on the projector. Up to 256 MB per file.</div></div>"
            + "<div class=\"card\"><label for=\"t\">Text or link</label><textarea id=\"t\" placeholder=\"Paste a link, a Wi-Fi password, a note…\"></textarea>"
            + "<button id=\"s\">Send text</button><div style=\"font-size:13px;opacity:.7;margin-top:8px\">Copied to the projector's clipboard.</div></div>"
            + "<div class=\"card\" id=\"log\">Ready.</div><script>"
            + "var k=new URLSearchParams(location.search).get('k')||'',log=document.getElementById('log'),bar=document.getElementById('p');"
            + "function say(m){log.textContent=m+'\\n'+log.textContent}"
            + "function send(path,body,type,progress){return new Promise(function(ok,ko){var x=new XMLHttpRequest();"
            + "x.open('POST',path+(path.indexOf('?')<0?'?':'&')+'k='+encodeURIComponent(k));if(type)x.setRequestHeader('Content-Type',type);"
            + "if(progress)x.upload.onprogress=function(e){if(e.lengthComputable){bar.hidden=false;bar.value=e.loaded/e.total}};"
            + "x.onload=function(){x.status==200?ok():ko(x.responseText||('Error '+x.status))};x.onerror=function(){ko('Connection lost')};x.send(body)})}"
            + "document.getElementById('f').onchange=async function(){var fs=Array.prototype.slice.call(this.files);this.value='';"
            + "for(var i=0;i<fs.length;i++){var f=fs[i];if(f.size>268435456){say('Too big (over 256 MB): '+f.name);continue}"
            + "say('Sending '+f.name+'…');try{await send('/api/file?name='+encodeURIComponent(f.name),f,f.type||'application/octet-stream',true);"
            + "say('Sent: '+f.name)}catch(e){say('Failed: '+f.name+' — '+e)}bar.hidden=true;bar.value=0}};"
            + "document.getElementById('s').onclick=async function(){var t=document.getElementById('t');if(!t.value){return}"
            + "try{await send('/api/text',new Blob([t.value]),'text/plain',false);say('Text sent');t.value=''}catch(e){say('Failed: '+e)}};"
            + "</script></body></html>";
    }
}
