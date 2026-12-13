package com.pyztech.heretic;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.*;

public class MainActivity extends Activity {
    private LinearLayout page;
    private EditText endpoint, model;
    private TextView status, result;
    private final int bg = Color.rgb(12,16,27), panel = Color.rgb(25,33,51), accent = Color.rgb(120,105,255);

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(22, 30, 22, 30); page.setBackgroundColor(bg);
        scroll.addView(page); setContentView(scroll);

        page.addView(text("PYZTECH", 13, 0xff9ca9c8, true));
        page.addView(text("Heretic", 32, Color.WHITE, true));
        page.addView(text("HYBRID MODEL STUDIO  •  v0.1.0", 11, 0xffaab4cc, true));
        addGap(22);
        status = text("●  Engine chưa kết nối", 14, 0xffffc36b, true); card(status);

        section("Kết nối engine");
        endpoint = field("http://127.0.0.1:8765"); card(endpoint);
        Button ping = button("KIỂM TRA KẾT NỐI");
        ping.setOnClickListener(v -> request("/health", null)); page.addView(ping);

        section("Model workspace");
        model = field("Qwen/Qwen3-4B-Instruct-2507"); card(model);
        Button inspect = button("KIỂM TRA MODEL / ENGINE");
        inspect.setOnClickListener(v -> {
            try { JSONObject j = new JSONObject(); j.put("model", model.getText().toString()); request("/inspect", j); }
            catch(Exception e) { show(e.toString()); }
        }); page.addView(inspect);

        section("Công cụ");
        addAction("Scorers & Modifiers", "Giao diện quản lý scorer và modifier do backend cung cấp.");
        addAction("Quantization", "Kiểm tra khả năng lượng tử hóa theo backend và phần cứng.");
        addAction("Export", "Xuất mô hình sau khi backend hoàn tất xử lý.");
        section("Kết quả");
        result = text("Chưa có tác vụ nào.", 13, 0xffd8def0, false); card(result);
        page.addView(text("APK là bảng điều khiển. Tác vụ PyTorch/Heretic nặng chạy trên Termux hoặc GPU cloud.", 12, 0xff8995b0, false));
    }

    private void section(String s) { addGap(20); page.addView(text(s.toUpperCase(), 12, 0xffaeb9d4, true)); addGap(8); }
    private TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(4, 8, 4, 8); return t;
    }
    private EditText field(String value) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setText(value); e.setTextColor(Color.WHITE);
        e.setTextSize(14); e.setPadding(14, 10, 14, 10); e.setBackgroundColor(panel); return e;
    }
    private void card(View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = 9;
        v.setBackgroundColor(panel); page.addView(v, p);
    }
    private Button button(String s) {
        Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE); b.setTextSize(12);
        b.setAllCaps(false); b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(accent));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin = 8;
        b.setLayoutParams(p); return b;
    }
    private void addAction(String name, String desc) {
        LinearLayout box = new LinearLayout(this); box.setOrientation(1); box.setPadding(12, 8, 12, 8); box.setBackgroundColor(panel);
        box.addView(text(name, 15, Color.WHITE, true)); box.addView(text(desc, 12, 0xffaab4cc, false));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.bottomMargin=8; page.addView(box,p);
    }
    private void addGap(int h) { View v = new View(this); page.addView(v, new LinearLayout.LayoutParams(1,h)); }
    private void show(String s) { runOnUiThread(() -> result.setText(s)); }
    private void request(String path, JSONObject body) {
        String base = endpoint.getText().toString().trim();
        status.setText("●  Đang kết nối..."); status.setTextColor(0xffffc36b);
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection)new URL(base + path).openConnection();
                c.setConnectTimeout(5000); c.setReadTimeout(8000);
                if (body != null) {
                    c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type","application/json");
                    try(OutputStream os=c.getOutputStream()){ os.write(body.toString().getBytes("UTF-8")); }
                }
                int code=c.getResponseCode(); InputStream in=(code<400)?c.getInputStream():c.getErrorStream();
                ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buf=new byte[2048]; int n;
                while((n=in.read(buf))!=-1) out.write(buf,0,n);
                String response=new String(out.toByteArray(),"UTF-8");
                runOnUiThread(() -> { status.setText("●  Engine đã phản hồi ("+code+")"); status.setTextColor(0xff72dfad); result.setText(response); });
            } catch(Exception e) {
                runOnUiThread(() -> { status.setText("●  Chưa kết nối được engine"); status.setTextColor(0xffff8b8b); result.setText("Không kết nối được: "+e.getMessage()+"\nKiểm tra Termux bridge hoặc endpoint cloud."); });
            } finally { if(c!=null)c.disconnect(); }
        }).start();
    }
}
