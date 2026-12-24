package com.script.bible;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Home: continue reading, go to a reference, pick a book. */
public class MainActivity extends Activity {
    private SharedPreferences sp;
    private TextView continueBtn, transBtn;
    private LinearLayout sections;
    private String lang = "en";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences("script", Context.MODE_PRIVATE);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.WHITE);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 10);
        root.setPadding(p, p, p, p);
        sv.addView(root);

        root.addView(Ui.label(this, "Script", 30), Ui.full(this));

        continueBtn = Ui.button(this, "Continue", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int b = sp.getInt("book", 0);
                int c = sp.getInt("chapter", 1);
                int vs = sp.getInt("verse", 0);
                Ui.openRef(MainActivity.this, new RefParser.Ref(b, c, vs, vs), false);
            }
        });
        root.addView(continueBtn, Ui.full(this));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(Ui.button(this, "Go to reference...", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.askRef(MainActivity.this);
            }
        }), Ui.weight(this, 2));
        transBtn = Ui.button(this, "", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final List<Bible.Trans> list = Bible.translations(MainActivity.this);
                String[] items = new String[list.size()];
                for (int i = 0; i < items.length; i++) {
                    items[i] = (list.get(i).id.equals(currentTrans()) ? "* " : "   ") + list.get(i).name
                            + "  (" + list.get(i).lang + ")";
                }
                Ui.dialog(MainActivity.this).setTitle("Translation")
                        .setItems(items, new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                sp.edit().putString("trans", list.get(which).id).commit();
                                refresh();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });
        row.addView(transBtn, Ui.weight(this, 1));
        root.addView(row, Ui.full(this));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.addView(Ui.button(this, "M'Cheyne plan", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MCheyneActivity.class));
            }
        }), Ui.weight(this, 1));
        row2.addView(Ui.button(this, "Apocrypha / Fathers", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, LibraryActivity.class));
            }
        }), Ui.weight(this, 1));
        root.addView(row2, Ui.full(this));

        sections = new LinearLayout(this);
        sections.setOrientation(LinearLayout.VERTICAL);
        root.addView(sections, Ui.full(this));

        setContentView(sv);
    }

    private void buildSections() {
        sections.removeAllViews();
        addSection(sections, Books.section(true, lang), 0, Books.OT_COUNT);
        addSection(sections, Books.section(false, lang), Books.OT_COUNT, Books.IDS.length);
    }

    private void addSection(LinearLayout root, String title, final int from, int to) {
        TextView t = Ui.label(this, title, 20);
        t.setPadding(Ui.dp(this, 2), Ui.dp(this, 14), 0, Ui.dp(this, 4));
        root.addView(t, Ui.full(this));
        String[] names = new String[to - from];
        for (int i = from; i < to; i++) names[i - from] = Books.name(i, lang);
        root.addView(Ui.grid(this, names, 3, new Ui.Pick() {
            @Override
            public void pick(int index) {
                openBook(from + index);
            }
        }));
    }

    private void openBook(int book) {
        if (Books.CHAPTERS[book] == 1) {
            Ui.openRef(this, new RefParser.Ref(book, 1, 0, 0), false);
        } else {
            Intent i = new Intent(this, ChapterActivity.class);
            i.putExtra("book", book);
            startActivity(i);
        }
    }

    private String currentTrans() {
        List<Bible.Trans> list = Bible.translations(this);
        String cur = sp.getString("trans", list.get(0).id);
        for (Bible.Trans t : list) {
            if (t.id.equals(cur)) return cur;
        }
        return list.get(0).id;
    }

    private void refresh() {
        transBtn.setText(Bible.transName(this, currentTrans()));
        String newLang = Bible.trans(this, currentTrans()).lang;
        if (sections.getChildCount() == 0 || !newLang.equals(lang)) {
            lang = newLang;
            buildSections();
        }
        if (sp.contains("book")) {
            int b = sp.getInt("book", 0);
            if (b < 0 || b >= Books.IDS.length) b = 0;
            int c = sp.getInt("chapter", 1);
            continueBtn.setText("Continue: " + Books.name(b, lang) + " " + c);
            continueBtn.setVisibility(View.VISIBLE);
        } else {
            continueBtn.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }
}
