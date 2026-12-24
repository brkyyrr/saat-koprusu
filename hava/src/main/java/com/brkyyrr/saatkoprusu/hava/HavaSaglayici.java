package com.brkyyrr.saatkoprusu.hava;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Open-Meteo'dan hava durumu getirir ve olduğu gibi Saat Köprüsü'ne verir. Dışarı çıkan tek bilgi, seçilen şehrin
 * adı (ararken) ve iki basamağa yuvarlanmış koordinatıdır. Saat, telefon ve sağlık bilgisi buraya hiç gelmez.
 */
public class HavaSaglayici extends ContentProvider {
    private static final long TAZE_MS = 25 * 60_000L;
    private static final int EN_COK_BAYT = 512 * 1024;

    @Override
    public Bundle call(String is, String arg, Bundle ek) {
        final Context c = getContext();
        final Bundle cevap = new Bundle();
        // Bu uygulamaya internet izni verildiği için çağıranı bir de burada sınıyoruz
        if (c == null || c.checkCallingPermission("com.brkyyrr.saatkoprusu.HAVA") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException();
        }
        final SharedPreferences kayit = c.getSharedPreferences("hava", Context.MODE_PRIVATE);
        try {
            switch (is) {
                case "ara" -> cevap.putString("json", indir("https://geocoding-api.open-meteo.com/v1/search?count=8&language=" + ("tr".equals(Locale.getDefault().getLanguage()) ? "tr" : "en") + "&format=json&name=" + Uri.encode(arg)));
                case "sec" -> kayit.edit().clear().putString("ad", ek.getString("ad"))
                        .putString("yer", String.format(Locale.ROOT, "latitude=%.2f&longitude=%.2f", ek.getDouble("enlem"), ek.getDouble("boylam"))).commit();
                case "veri" -> veri(kayit, cevap);
                default -> throw new IllegalArgumentException(is);
            }
        } catch (IOException e) {
            Log.w("SaatKoprusuHava", "Alınamadı: " + e);
            cevap.putBoolean("hata", true);
        }
        return cevap;
    }

    private static synchronized void veri(SharedPreferences kayit, Bundle cevap) {
        final String yer = kayit.getString("yer", null);
        cevap.putString("ad", kayit.getString("ad", null));
        if (yer == null) return;
        final long gecen = System.currentTimeMillis() - kayit.getLong("an", 0);
        if (gecen < 0 || gecen > TAZE_MS) {
            try {
                final String json = indir("https://api.open-meteo.com/v1/forecast?" + yer
                        + "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,wind_direction_10m,pressure_msl"
                        + "&hourly=temperature_2m,weather_code,precipitation_probability,uv_index&forecast_hours=24"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max&forecast_days=7"
                        + "&timezone=auto&timeformat=unixtime");
                kayit.edit().putString("json", json).putLong("an", System.currentTimeMillis()).apply();
            } catch (IOException e) {
                Log.w("SaatKoprusuHava", "Yenilenemedi: " + e);
                cevap.putBoolean("hata", true);
            }
        }
        cevap.putString("json", kayit.getString("json", null));
    }

    private static String indir(String adres) throws IOException {
        final HttpURLConnection b = (HttpURLConnection) new URL(adres).openConnection();
        try {
            b.setConnectTimeout(5000);
            b.setReadTimeout(7000);
            // Varsayılan değer telefonun modelini yazar
            b.setRequestProperty("User-Agent", "hava/1.1");
            if (b.getResponseCode() != 200) throw new IOException("kod " + b.getResponseCode());
            try (InputStream i = b.getInputStream()) {
                return new String(i.readNBytes(EN_COK_BAYT), StandardCharsets.UTF_8);
            }
        } finally {
            b.disconnect();
        }
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
