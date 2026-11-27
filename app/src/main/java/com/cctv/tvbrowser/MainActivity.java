package com.cctv.tvbrowser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private EditText urlInput;
    private GridView grid;
    private TextView empty;
    private final List<Bookmark> items = new ArrayList<>();
    private Adapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        urlInput = findViewById(R.id.url);
        grid = findViewById(R.id.grid);
        empty = findViewById(R.id.empty);

        adapter = new Adapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Bookmark b = items.get(position);
                UrlUtil.open(MainActivity.this, b.url, b.mode);
            }
        });
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                showItemMenu(position);
                return true;
            }
        });

        findViewById(R.id.btn_go).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openTyped();
            }
        });
        findViewById(R.id.btn_add).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String url = UrlUtil.normalize(urlInput.getText().toString());
                editDialog(-1, new Bookmark(url.isEmpty() ? "" : UrlUtil.guessTitle(url), url, UrlUtil.MODE_AUTO));
            }
        });
        urlInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                        && event.getAction() == KeyEvent.ACTION_DOWN)) {
                    openTyped();
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        items.clear();
        items.addAll(BookmarkStore.load(this));
        adapter.notifyDataSetChanged();
        boolean has = !items.isEmpty();
        grid.setVisibility(has ? View.VISIBLE : View.GONE);
        empty.setVisibility(has ? View.GONE : View.VISIBLE);
        if (has && !urlInput.hasFocus()) grid.requestFocus();
    }

    private void openTyped() {
        String url = UrlUtil.normalize(urlInput.getText().toString());
        if (url.isEmpty()) {
            Toast.makeText(this, "Ketik alamat dulu", Toast.LENGTH_SHORT).show();
            return;
        }
        UrlUtil.open(this, url, UrlUtil.MODE_AUTO);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_INFO
                || keyCode == KeyEvent.KEYCODE_PROG_RED) {
            int pos = grid.getSelectedItemPosition();
            if (grid.hasFocus() && pos >= 0 && pos < items.size()) {
                showItemMenu(pos);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void showItemMenu(final int position) {
        final Bookmark b = items.get(position);
        String[] opts = {"Buka (otomatis)", "Buka sebagai halaman web", "Putar di pemutar video",
                "Edit", "Pindah ke atas", "Hapus"};
        new AlertDialog.Builder(this)
                .setTitle(b.title)
                .setItems(opts, (d, which) -> {
                    switch (which) {
                        case 0: UrlUtil.open(this, b.url, b.mode); break;
                        case 1: UrlUtil.open(this, b.url, UrlUtil.MODE_WEB); break;
                        case 2: UrlUtil.open(this, b.url, UrlUtil.MODE_VIDEO); break;
                        case 3: editDialog(position, b); break;
                        case 4:
                            if (position > 0) {
                                items.remove(position);
                                items.add(0, b);
                                BookmarkStore.save(this, items);
                                reload();
                            }
                            break;
                        case 5:
                            new AlertDialog.Builder(this)
                                    .setMessage("Hapus \"" + b.title + "\"?")
                                    .setPositiveButton("Hapus", (d2, w2) -> {
                                        items.remove(position);
                                        BookmarkStore.save(this, items);
                                        reload();
                                    })
                                    .setNegativeButton("Batal", null)
                                    .show();
                            break;
                    }
                })
                .show();
    }

    /** position = -1 untuk bookmark baru. */
    private void editDialog(final int position, final Bookmark src) {
        editBookmarkDialog(this, src, b -> {
            if (position >= 0 && position < items.size()) {
                items.set(position, b);
                BookmarkStore.save(this, items);
            } else {
                BookmarkStore.add(this, b);
            }
            reload();
        });
    }

    public interface OnSaved {
        void saved(Bookmark b);
    }

    /** Dialog tambah/edit bookmark, dipakai juga dari browser & pemutar. */
    public static void editBookmarkDialog(final Activity a, Bookmark src, final OnSaved cb) {
        int pad = (int) (20 * a.getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);

        final EditText title = new EditText(a);
        title.setHint("Nama (mis. CCTV Simpang Lima)");
        title.setSingleLine(true);
        title.setText(src.title);
        box.addView(title);

        final EditText url = new EditText(a);
        url.setHint("Link (http://, rtsp://, .m3u8)");
        url.setSingleLine(true);
        url.setText(src.url);
        box.addView(url);

        TextView lbl = new TextView(a);
        lbl.setText("Cara membuka:");
        lbl.setPadding(0, pad / 2, 0, 0);
        box.addView(lbl);

        final RadioGroup rg = new RadioGroup(a);
        String[] labels = {"Otomatis", "Halaman web", "Pemutar video"};
        final String[] modes = {UrlUtil.MODE_AUTO, UrlUtil.MODE_WEB, UrlUtil.MODE_VIDEO};
        for (int i = 0; i < labels.length; i++) {
            RadioButton rb = new RadioButton(a);
            rb.setId(1000 + i);
            rb.setText(labels[i]);
            rg.addView(rb);
            if (modes[i].equals(src.mode)) rb.setChecked(true);
        }
        if (rg.getCheckedRadioButtonId() == -1) rg.check(1000);
        box.addView(rg);

        new AlertDialog.Builder(a)
                .setTitle(src.url == null || src.url.isEmpty() ? "Tambah bookmark" : "Simpan bookmark")
                .setView(box)
                .setPositiveButton("Simpan", (d, w) -> {
                    String u = UrlUtil.normalize(url.getText().toString());
                    if (u.isEmpty()) {
                        Toast.makeText(a, "Link kosong", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String t = title.getText().toString().trim();
                    if (t.isEmpty()) t = UrlUtil.guessTitle(u);
                    int idx = rg.getCheckedRadioButtonId() - 1000;
                    String m = idx >= 0 && idx < modes.length ? modes[idx] : UrlUtil.MODE_AUTO;
                    cb.saved(new Bookmark(t, u, m));
                    Toast.makeText(a, "Tersimpan", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int position, View v, ViewGroup parent) {
            if (v == null) {
                v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_bookmark, parent, false);
            }
            Bookmark b = items.get(position);
            ((TextView) v.findViewById(R.id.title)).setText(b.title);
            String tag = UrlUtil.MODE_VIDEO.equals(b.mode) ? "[Video] "
                    : UrlUtil.MODE_WEB.equals(b.mode) ? "[Web] " : "";
            ((TextView) v.findViewById(R.id.subtitle)).setText(tag + b.url);
            return v;
        }
    }
}
