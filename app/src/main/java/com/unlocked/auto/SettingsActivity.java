package com.unlocked.auto;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    SharedPreferences sp;
    String[] keys = {"ads", "billing", "vip", "coins", "log"};
    String[] labels = {
            "إخفاء الإعلانات (بانر + بيني + مكافأة تُحتسب بدون مشاهدة)",
            "تزييف الشراء (اشتراك Premium يتفعّل تلقائياً)",
            "تفعيل دوال VIP / Premium / Subscribed",
            "عملات 999,999 تلقائياً (Coins / Credits / Balance)",
            "اللوق (للمطور / التصحيح فقط)"
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("cfg", MODE_PRIVATE);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.parseColor("#0B0B10"));
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(60, 90, 60, 90);
        sv.addView(ll);

        TextView t = new TextView(this);
        t.setText("AutoUnlock\nإزالة إعلانات + فتح VIP + عملات");
        t.setTextColor(Color.WHITE);
        t.setTextSize(22);
        t.setGravity(Gravity.CENTER);
        ll.addView(t);

        TextView hint = new TextView(this);
        hint.setText("خلّها كلها ON ← احفظ ← داخل LSPosed فعّل الموديول واختر التطبيق ← اقفله من الخلفية وافتحه.");
        hint.setTextColor(Color.parseColor("#9AA0B4"));
        hint.setTextSize(14);
        hint.setPadding(0, 24, 0, 40);
        ll.addView(hint);

        for (int i = 0; i < keys.length; i++) {
            Switch sw = new Switch(this);
            sw.setText(labels[i]);
            sw.setTextColor(Color.WHITE);
            sw.setTextSize(16);
            sw.setPadding(0, 20, 0, 20);
            sw.setChecked(sp.getBoolean(keys[i], true));
            final String k = keys[i];
            sw.setOnCheckedChangeListener((btn, checked) -> { sp.edit().putBoolean(k, checked).commit(); makeReadable(); });
            ll.addView(sw);
        }

        Button save = new Button(this);
        save.setText("حفظ الإعدادات");
        save.setTextSize(17);
        save.setOnClickListener(v -> { makeReadable(); Toast.makeText(this, "تم الحفظ ✅ اقفل التطبيق المستهدف وافتحه", Toast.LENGTH_LONG).show(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 40;
        ll.addView(save, lp);

        TextView f = new TextView(this);
        f.setText("إذا بقي شيء مقفول: فعّل اللوق، افتح التطبيق، وشوف سطور AutoUnlock من صفحة Logs في LSPosed وأرسلها لي لأضيف هوك مخصص.");
        f.setTextColor(Color.parseColor("#9AA0B4"));
        f.setTextSize(14);
        f.setPadding(0, 40, 0, 0);
        ll.addView(f);

        setContentView(sv);
    }

    void makeReadable() {
        try {
            sp.edit().commit();
            String p = getFilesDir().getParent() + "/shared_prefs/cfg.xml";
            new java.io.File(p).setReadable(true, false);
        } catch (Throwable ignored) {}
    }
}
