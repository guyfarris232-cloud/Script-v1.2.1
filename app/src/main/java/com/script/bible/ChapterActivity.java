package com.script.bible;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Chapter picker for one book. */
public class ChapterActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final int book = getIntent().getIntExtra("book", 0);
        int count = Books.CHAPTERS[book];
        final String lang = Bible.trans(this, getSharedPreferences("script", MODE_PRIVATE)
                .getString("trans", "niv")).lang;

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.WHITE);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 10);
        root.setPadding(p, p, p, p);
        sv.addView(root);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(Ui.button(this, "Back", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }), Ui.weight(this, 1));
        top.addView(Ui.label(this, Books.name(book, lang), 24), Ui.weight(this, 3));
        root.addView(top, Ui.full(this));
        String title = Titles.get(book, lang);
        if (title != null) {
            TextView tt = Ui.label(this, title, 16);
            tt.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), 0, 0);
            root.addView(tt, Ui.full(this));
        }

        String[] labels = new String[count];
        for (int i = 0; i < count; i++) labels[i] = String.valueOf(i + 1);
        View grid = Ui.grid(this, labels, 5, new Ui.Pick() {
            @Override
            public void pick(int index) {
                Ui.openRef(ChapterActivity.this, new RefParser.Ref(book, index + 1, 0, 0), false);
                finish(); // Back from the reader then skips this picker
            }
        });
        grid.setPadding(0, Ui.dp(this, 10), 0, 0);
        root.addView(grid);

        setContentView(sv);
    }
}
