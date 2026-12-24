package com.script.bible;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.json.JSONArray;

import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** M'Cheyne one-year reading plan: month -> day -> the day's four readings (tap one to read it). */
public class MCheyneActivity extends Activity {
    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};
    private static final String[] SHORT = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct",
            "Nov", "Dec"};
    private static final int[] DAYS = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31}; // plan has no Feb 29

    /** Lower-case abbreviations used by the plan file, indexed by book number. */
    private static final String[] ABBR = {
        "gen",
        "ex",
        "lev",
        "num",
        "deut",
        "josh",
        "judg",
        "ruth",
        "1sam",
        "2sam",
        "1kgs",
        "2kgs",
        "1chr",
        "2chr",
        "ezra",
        "neh",
        "est",
        "job",
        "ps",
        "prov",
        "eccl",
        "sng",
        "isa",
        "jer",
        "lam",
        "ezek",
        "dan",
        "hos",
        "joel",
        "amos",
        "obad",
        "jonah",
        "mic",
        "nahum",
        "hab",
        "zeph",
        "hag",
        "zech",
        "mal",
        "matt",
        "mark",
        "luke",
        "john",
        "acts",
        "rom",
        "1cor",
        "2cor",
        "gal",
        "eph",
        "phil",
        "col",
        "1thes",
        "2thes",
        "1tim",
        "2tim",
        "titus",
        "phm",
        "heb",
        "jas",
        "1pet",
        "2pet",
        "1jn",
        "2jn",
        "3jn",
        "jude",
        "rev"
    };

    private static final Pattern READING = Pattern.compile("^(.*?)\\s*(\\d+)(?:\\s*[-\u2013]\\s*(\\d+))?$");

    private JSONArray days;
    private String lang = "en";

    private static int offset(int month) {
        int o = 0;
        for (int i = 0; i < month; i++) o += DAYS[i];
        return o;
    }

    private static String norm(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isLetterOrDigit(ch)) sb.append(Character.toLowerCase(ch));
        }
        return sb.toString();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        lang = Bible.trans(this, getSharedPreferences("script", Context.MODE_PRIVATE).getString("trans", "niv")).lang;
        final int month = getIntent().getIntExtra("month", -1);
        final int day = getIntent().getIntExtra("day", 0);
        try {
            days = new org.json.JSONObject(Library.readAsset(this, "mcheyne.json")).getJSONArray("days");
        } catch (Exception e) {
            finish();
            return;
        }

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.WHITE);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 10);
        root.setPadding(p, p, p, p);
        sv.addView(root);

        String title = "M'Cheyne reading plan";
        if (month >= 0 && day == 0) title = MONTHS[month];
        if (month >= 0 && day > 0) title = MONTHS[month] + " " + day;
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(Ui.button(this, "Back", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }), Ui.weight(this, 1));
        top.addView(Ui.label(this, title, 20), Ui.weight(this, 3));
        root.addView(top, Ui.full(this));

        if (month < 0) {
            Calendar cal = Calendar.getInstance();
            final int tm = cal.get(Calendar.MONTH);
            int td = cal.get(Calendar.DAY_OF_MONTH);
            if (td > DAYS[tm]) td = DAYS[tm];
            final int tday = td;
            root.addView(Ui.button(this, "Today: " + SHORT[tm] + " " + tday, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    open(tm, tday, false);
                }
            }), Ui.full(this));
            root.addView(Ui.grid(this, MONTHS, 3, new Ui.Pick() {
                @Override
                public void pick(int index) {
                    Intent i = new Intent(MCheyneActivity.this, MCheyneActivity.class);
                    i.putExtra("month", index);
                    startActivity(i);
                }
            }), Ui.full(this));
        } else if (day == 0) {
            String[] labels = new String[DAYS[month]];
            for (int i = 0; i < labels.length; i++) labels[i] = String.valueOf(i + 1);
            root.addView(Ui.grid(this, labels, 5, new Ui.Pick() {
                @Override
                public void pick(int index) {
                    open(month, index + 1, false);
                }
            }), Ui.full(this));
        } else {
            JSONArray readings;
            try {
                readings = days.getJSONObject(offset(month) + day - 1).getJSONArray("readings");
            } catch (Exception e) {
                finish();
                return;
            }
            final String[] raw = new String[readings.length()];
            String[] labels = new String[raw.length];
            for (int i = 0; i < raw.length; i++) {
                try {
                    raw[i] = readings.getString(i);
                } catch (Exception e) {
                    raw[i] = "";
                }
                labels[i] = label(raw[i]);
            }
            root.addView(Ui.grid(this, labels, 1, new Ui.Pick() {
                @Override
                public void pick(int index) {
                    RefParser.Ref r = ref(raw[index]);
                    if (r != null) Ui.openRef(MCheyneActivity.this, r, false);
                }
            }), Ui.full(this));

            // previous / next day (replaces this screen so Back still goes up to the month)
            LinearLayout nav = new LinearLayout(this);
            nav.setOrientation(LinearLayout.HORIZONTAL);
            final int idx = offset(month) + day - 1;
            nav.addView(Ui.button(this, "< Previous day", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    step(idx - 1);
                }
            }), Ui.weight(this, 1));
            nav.addView(Ui.button(this, "Next day >", new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    step(idx + 1);
                }
            }), Ui.weight(this, 1));
            root.addView(nav, Ui.full(this));
        }
        setContentView(sv);
    }

    private void step(int idx) {
        int total = 0;
        for (int i = 0; i < DAYS.length; i++) total += DAYS[i];
        idx = (idx + total) % total;
        int m = 0;
        while (idx >= DAYS[m]) {
            idx -= DAYS[m];
            m++;
        }
        open(m, idx + 1, true);
    }

    private void open(int month, int day, boolean replace) {
        Intent i = new Intent(this, MCheyneActivity.class);
        i.putExtra("month", month);
        i.putExtra("day", day);
        startActivity(i);
        if (replace) finish();
    }

    private RefParser.Ref ref(String s) {
        Matcher m = READING.matcher(s.trim());
        if (!m.matches()) return null;
        String a = norm(m.group(1));
        for (int b = 0; b < ABBR.length; b++) {
            if (ABBR[b].equals(a)) {
                int ch = Integer.parseInt(m.group(2));
                if (ch < 1 || ch > Books.CHAPTERS[b]) ch = 1;
                return new RefParser.Ref(b, ch, 0, 0);
            }
        }
        return null;
    }

    /** "1 Kgs 4-5" -> book name in the current translation's language + chapters. */
    private String label(String s) {
        Matcher m = READING.matcher(s.trim());
        RefParser.Ref r = ref(s);
        if (r == null || !m.matches()) return s;
        return Books.name(r.book, lang) + " " + m.group(2) + (m.group(3) != null ? "-" + m.group(3) : "");
    }
}
