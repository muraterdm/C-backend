package com.muraterdm.nobettakvimi;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.Calendar;

/**
 * Nöbet Takvimi web uygulamasını (GitHub Pages) açar ve ona telefonun takvimine
 * doğrudan yazabilen küçük bir köprü (window.NobetAndroid) verir.
 */
public class MainActivity extends Activity {
    static final String HOST = "muraterdm.github.io";
    static final String BASE = "https://" + HOST + "/C-backend/";
    static final String MARKER = "Nöbet Takvimi uygulamasıyla eklendi";
    static final int REQ_FILE = 1, REQ_CAL = 2;

    private WebView web;
    private volatile String currentUrl = "";
    private ValueCallback<Uri[]> fileCb;
    private Runnable pendingCal;          // takvim izni verilince çalışacak işlem
    private String pendingCbId;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        web = new WebView(this);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setSupportMultipleWindows(false);   // window.open aynı görünümde açılır → aşağıda dışarı yönlendirilir
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setUserAgentString(s.getUserAgentString() + " NobetTakvimiApp/1");

        web.addJavascriptInterface(new Bridge(), "NobetAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return handleUrl(r.getUrl());
            }
            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) { currentUrl = url; }
            @Override
            public void doUpdateVisitedHistory(WebView v, String url, boolean reload) { currentUrl = url; }
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                v.loadDataWithBaseURL(null,
                    "<meta name=viewport content='width=device-width'><body style='font-family:sans-serif;padding:24px;text-align:center'>"
                    + "<h3>İnternete bağlanılamadı</h3><p>Uygulama ilk açılışta internet ister; sonra internetsiz de açılır.</p>"
                    + "<p><a href='" + BASE + "' style='font-size:18px'>Tekrar dene</a></p></body>",
                    "text/html", "utf-8", null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                try {
                    startActivityForResult(p.createIntent(), REQ_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });

        if (saved != null) web.restoreState(saved);
        else web.loadUrl(BASE);
    }

    /** Uygulamanın kendi sayfaları içeride, geri kalan her şey (Google Takvim, AI Studio…) dışarıda açılır. */
    boolean handleUrl(Uri u) {
        String scheme = u.getScheme() == null ? "" : u.getScheme();
        if (scheme.equals("https") && HOST.equals(u.getHost()) && u.getPath() != null && u.getPath().startsWith("/C-backend/")) return false;
        try {
            Intent i = scheme.equals("intent") ? Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, u);
            startActivity(i);
        } catch (Exception ignored) { }
        return true;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FILE && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            fileCb = null;
        }
    }

    // ---------- takvim izni ----------
    boolean hasCalendarPermission() {
        return Build.VERSION.SDK_INT < 23
            || (checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED);
    }

    void withCalendar(String cbId, Runnable job) {
        if (hasCalendarPermission()) { new Thread(job).start(); return; }
        runOnUiThread(() -> {
            if (pendingCbId != null) reply(pendingCbId, error("İzin isteği yarıda kaldı"));
            pendingCal = job;
            pendingCbId = cbId;
            requestPermissions(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR}, REQ_CAL);
        });
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        if (req != REQ_CAL || pendingCbId == null) return;
        Runnable job = pendingCal;
        String cb = pendingCbId;
        pendingCal = null;
        pendingCbId = null;
        if (hasCalendarPermission()) new Thread(job).start();
        else reply(cb, error("Takvim izni verilmedi. Telefonun Ayarlar → Uygulamalar → Nöbet Takvimi → İzinler'den Takvim'e izin verebilirsin."));
    }

    // ---------- sayfaya yanıt ----------
    void reply(String cbId, JSONObject o) {
        String js = "window.__nobetAndroidCb && window.__nobetAndroidCb(" + JSONObject.quote(cbId) + "," + JSONObject.quote(o.toString()) + ")";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    static JSONObject error(String msg) {
        JSONObject o = new JSONObject();
        try { o.put("error", msg); } catch (Exception ignored) { }
        return o;
    }

    /** "YYYY-MM-DD" → o günün UTC gece yarısı (tüm gün etkinlikleri Android'de UTC ile saklanır). */
    static long utcDay(String date, int plusDays) {
        String[] p = date.split("-");
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]) + plusDays);
        return c.getTimeInMillis();
    }

    // ---------- köprü ----------
    class Bridge {
        boolean allowed() { return currentUrl.startsWith(BASE); }

        @JavascriptInterface
        public String version() { return "1"; }

        /** Yazılabilir takvimleri listeler: [{id, name, account, primary}] */
        @JavascriptInterface
        public void calendars(String cbId) {
            if (!allowed()) return;
            withCalendar(cbId, () -> {
                try {
                    JSONArray arr = new JSONArray();
                    String[] cols = {CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                        CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.IS_PRIMARY,
                        CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.VISIBLE};
                    try (Cursor c = getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, cols,
                            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + ">=?",
                            new String[]{String.valueOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR)}, null)) {
                        while (c != null && c.moveToNext()) {
                            JSONObject o = new JSONObject();
                            o.put("id", c.getLong(0));
                            o.put("name", c.getString(1));
                            o.put("account", c.getString(2));
                            o.put("primary", c.getInt(3) == 1);
                            o.put("visible", c.getInt(5) == 1);
                            arr.put(o);
                        }
                    }
                    JSONObject r = new JSONObject();
                    r.put("calendars", arr);
                    reply(cbId, r);
                } catch (Exception e) {
                    reply(cbId, error("Takvimler okunamadı: " + e.getMessage()));
                }
            });
        }

        /**
         * Bir ayın nöbetlerini seçilen takvime yazar.
         * payload: {calendarId, name, from:"YYYY-MM-DD", to:"YYYY-MM-DD" (hariç), events:[{date, title}]}
         * Daha önce bu uygulamayla eklenmiş, aynı kişiye ait ve artık listede olmayan etkinlikler silinir;
         * zaten var olanlar tekrar eklenmez.
         */
        @JavascriptInterface
        public void addEvents(String payload, String cbId) {
            if (!allowed()) return;
            withCalendar(cbId, () -> {
                try {
                    JSONObject p = new JSONObject(payload);
                    long calId = p.getLong("calendarId");
                    String prefix = p.getString("name") + " - ";
                    long from = utcDay(p.getString("from"), 0), to = utcDay(p.getString("to"), 0);
                    JSONArray evs = p.getJSONArray("events");
                    Map<String, String> wanted = new HashMap<>();   // "dtstart|title" → date
                    for (int i = 0; i < evs.length(); i++) {
                        JSONObject e = evs.getJSONObject(i);
                        wanted.put(utcDay(e.getString("date"), 0) + "|" + e.getString("title"), e.getString("date"));
                    }
                    ContentResolver cr = getContentResolver();
                    Set<String> existing = new HashSet<>();
                    int removed = 0;
                    String[] cols = {CalendarContract.Events._ID, CalendarContract.Events.DTSTART, CalendarContract.Events.TITLE};
                    try (Cursor c = cr.query(CalendarContract.Events.CONTENT_URI, cols,
                            CalendarContract.Events.CALENDAR_ID + "=? AND " + CalendarContract.Events.DTSTART + ">=? AND "
                                + CalendarContract.Events.DTSTART + "<? AND " + CalendarContract.Events.DESCRIPTION + "=? AND "
                                + CalendarContract.Events.DELETED + "=0",
                            new String[]{String.valueOf(calId), String.valueOf(from), String.valueOf(to), MARKER}, null)) {
                        while (c != null && c.moveToNext()) {
                            String key = c.getLong(1) + "|" + c.getString(2);
                            String title = c.getString(2) == null ? "" : c.getString(2);
                            if (wanted.containsKey(key) && !existing.contains(key)) existing.add(key);
                            else if (title.startsWith(prefix) || wanted.containsKey(key)) {
                                cr.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, c.getLong(0)), null, null);
                                removed++;
                            }
                        }
                    }
                    int added = 0;
                    for (Map.Entry<String, String> w : wanted.entrySet()) {
                        if (existing.contains(w.getKey())) continue;
                        ContentValues v = new ContentValues();
                        v.put(CalendarContract.Events.CALENDAR_ID, calId);
                        v.put(CalendarContract.Events.TITLE, w.getKey().substring(w.getKey().indexOf('|') + 1));
                        v.put(CalendarContract.Events.DESCRIPTION, MARKER);
                        v.put(CalendarContract.Events.DTSTART, utcDay(w.getValue(), 0));
                        v.put(CalendarContract.Events.DTEND, utcDay(w.getValue(), 1));
                        v.put(CalendarContract.Events.ALL_DAY, 1);
                        v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC");
                        v.put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_FREE);
                        if (cr.insert(CalendarContract.Events.CONTENT_URI, v) != null) added++;
                    }
                    JSONObject r = new JSONObject();
                    r.put("added", added);
                    r.put("kept", existing.size());
                    r.put("removed", removed);
                    reply(cbId, r);
                } catch (Exception e) {
                    reply(cbId, error("Takvime yazılamadı: " + e.getMessage()));
                }
            });
        }

        /** Telefonun takvim uygulamasını verilen günde açar. */
        @JavascriptInterface
        public void openCalendar(String date) {
            if (!allowed()) return;
            Calendar c = Calendar.getInstance();
            String[] p = date.split("-");
            c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]), 9, 0, 0);
            Uri u = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(String.valueOf(c.getTimeInMillis())).build();
            runOnUiThread(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
            });
        }
    }
}
