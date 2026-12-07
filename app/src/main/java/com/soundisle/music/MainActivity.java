package com.soundisle.music;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.media.MediaPlayer;
import android.app.DownloadManager;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {

    LinearLayout root, list;
    EditText search;
    TextView now, mode;
    MediaPlayer player;

    ArrayList<JSONObject> tracks = new ArrayList<>();
    HashSet<String> favorites = new HashSet<>();

    int index = -1;
    int playMode = 0;

    int dp(int v) {
        return (int)(v * getResources().getDisplayMetrics().density);
    }

    TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        return t;
    }

    Button button(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setBackgroundTintList(
            android.content.res.ColorStateList.valueOf(0xff292e43)
        );
        return b;
    }

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(0xff10121c);
        getWindow().setNavigationBarColor(0xff10121c);

        favorites.addAll(
            getPreferences(0).getStringSet("fav", new HashSet<>())
        );

        build();
    }

    void build() {
        root = new LinearLayout(this);
        root.setOrientation(1);
        root.setPadding(dp(16), dp(18), dp(16), dp(8));
        root.setBackgroundColor(0xff10121c);

        TextView title = text("声屿音乐", 29);
        title.setTypeface(null, 1);
        root.addView(title);

        TextView subtitle = text("SOUND ISLE · 音乐随行", 12);
        subtitle.setTextColor(0xffaab0c5);
        root.addView(subtitle);

        search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("搜索歌名或艺术家");
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xff9aa0b5);
        search.setBackgroundColor(0xff202438);
        root.addView(search, new LinearLayout.LayoutParams(-1, dp(52)));

        Button go = button("搜索开放音乐");
        root.addView(go);
        go.setOnClickListener(v ->
            lookup(search.getText().toString())
        );

        Button local = button("导入手机本地音乐");
        root.addView(local);
        local.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("audio/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, 10);
        });

        Button fav = button("我的收藏");
        root.addView(fav);
        fav.setOnClickListener(v -> showFav());

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(1);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        now = text("尚未播放", 13);
        root.addView(now);

        LinearLayout controls = new LinearLayout(this);

        Button prev = button("上一首");
        Button play = button("播放 / 暂停");
        Button next = button("下一首");

        controls.addView(prev, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(play, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(next, new LinearLayout.LayoutParams(0, dp(48), 1));

        root.addView(controls);

        prev.setOnClickListener(v -> step(-1));
        next.setOnClickListener(v -> step(1));
        play.setOnClickListener(v -> toggle());

        mode = text("播放模式：顺序播放", 14);
        mode.setGravity(Gravity.CENTER);
        root.addView(mode, new LinearLayout.LayoutParams(-1, dp(45)));

        mode.setOnClickListener(v -> {
            playMode = (playMode + 1) % 3;
            String[] names = {"顺序播放", "单曲循环", "随机播放"};
            mode.setText("播放模式：" + names[playMode]);
        });

        setContentView(root);
    }void lookup(String q) {
        if (q.trim().isEmpty()) {
            toast("先输入歌名");
            return;
        }

        list.removeAllViews();
        list.addView(text("正在搜索开放音乐……", 14));

        new Thread(() -> {
            try {
                String api = "https://archive.org/advancedsearch.php?q="
                    + URLEncoder.encode(q, "UTF-8")
                    + "+AND+mediatype%3Aaudio&fl%5B%5D=identifier"
                    + "&fl%5B%5D=title&rows=30&page=1&output=json";

                HttpURLConnection c = (HttpURLConnection)
                    new URL(api).openConnection();
                c.setConnectTimeout(12000);
                c.setReadTimeout(12000);

                JSONObject data = new JSONObject(
                    new String(c.getInputStream().readAllBytes(), "UTF-8")
                );

                JSONArray docs = data.getJSONObject("response")
                    .getJSONArray("docs");

                ArrayList<JSONObject> result = new ArrayList<>();

                for (int i = 0; i < docs.length(); i++) {
                    JSONObject item = docs.getJSONObject(i);
                    item.put("local", false);
                    result.add(item);
                }

                runOnUiThread(() -> {
                    tracks.clear();
                    tracks.addAll(result);
                    render();
                });

                c.disconnect();

            } catch (Exception e) {
                runOnUiThread(() -> toast("搜索失败，请检查网络"));
            }
        }).start();
    }

    void render() {
        list.removeAllViews();

        if (tracks.isEmpty()) {
            list.addView(text("暂无歌曲，试试其他关键词", 14));
            return;
        }

        for (int i = 0; i < tracks.size(); i++) {
            final int pos = i;
            JSONObject item = tracks.get(i);

            String name = item.optString("title", "未知歌曲");

            Button song = button("♫  " + name);
            list.addView(song);

            song.setOnClickListener(v -> {
                index = pos;
                resolveAndPlay(item);
            });

            Button collect = button(
                favorites.contains(item.optString("identifier"))
                    ? "★ 已收藏"
                    : "☆ 收藏"
            );

            list.addView(collect);

            collect.setOnClickListener(v -> {
                String id = item.optString("identifier");

                if (favorites.contains(id)) {
                    favorites.remove(id);
                } else {
                    favorites.add(id);
                }

                getPreferences(0).edit()
                    .putStringSet("fav", new HashSet<>(favorites))
                    .apply();

                render();
            });
        }
    }

    interface UrlCallback {
        void done(String url);
    }

    void resolve(JSONObject item, UrlCallback callback) {
        new Thread(() -> {
            String audioUrl = "";

            try {
                String id = item.optString("identifier");

                String api = "https://archive.org/metadata/"
                    + URLEncoder.encode(id, "UTF-8");

                HttpURLConnection c = (HttpURLConnection)
                    new URL(api).openConnection();
                c.setConnectTimeout(12000);
                c.setReadTimeout(12000);

                JSONObject data = new JSONObject(
                    new String(c.getInputStream().readAllBytes(), "UTF-8")
                );

                JSONArray files = data.getJSONArray("files");

                for (int i = 0; i < files.length(); i++) {
                    JSONObject f = files.getJSONObject(i);
                    String name = f.optString("name").toLowerCase();

                    if (name.endsWith(".mp3")
                        || name.endsWith(".m4a")
                        || name.endsWith(".ogg")) {

                        audioUrl = "https://archive.org/download/"
                            + URLEncoder.encode(id, "UTF-8")
                            + "/" + URLEncoder.encode(
                                f.optString("name"), "UTF-8"
                            );
                        break;
                    }
                }

                c.disconnect();

            } catch (Exception ignored) {
            }

            final String result = audioUrl;

            runOnUiThread(() -> callback.done(result));
        }).start();
    }

    void resolveAndPlay(JSONObject item) {
        now.setText("正在加载：" + item.optString("title"));

        resolve(item, url -> {
            if (url.isEmpty()) {
                toast("暂时找不到可播放的音频");
                return;
            }

            try {
                if (player != null) {
                    player.release();
                }

                player = new MediaPlayer();
                player.setDataSource(url);

                player.setOnPreparedListener(mp -> {
                    mp.start();
                    now.setText("正在播放：" + item.optString("title"));
                });

                player.setOnCompletionListener(mp -> {
                    if (playMode == 1) {
                        resolveAndPlay(item);
                    } else {
                        step(1);
                    }
                });

                player.prepareAsync();

            } catch (Exception e) {
                toast("播放失败");
            }
        });
    }

    void download(JSONObject item) {
        resolve(item, url -> {
            if (url.isEmpty()) {
                toast("没有找到可下载的音频");
                return;
            }

            try {
                DownloadManager.Request request =
                    new DownloadManager.Request(Uri.parse(url));

                request.setTitle(item.optString("title", "音乐"));
                request.setDescription("声屿音乐下载");
                request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                );

                DownloadManager manager =
                    (DownloadManager) getSystemService(DOWNLOAD_SERVICE);

                manager.enqueue(request);
                toast("已加入下载任务");

            } catch (Exception e) {
                toast("下载失败");
            }
        });
    }void showFav() {
        list.removeAllViews();

        for (int i = 0; i < tracks.size(); i++) {
            JSONObject item = tracks.get(i);
            String id = item.optString("identifier");

            if (!favorites.contains(id)) continue;

            Button song = button("★  " + item.optString("title"));
            list.addView(song);

            song.setOnClickListener(v -> {
                index = tracks.indexOf(item);
                resolveAndPlay(item);
            });
        }

        if (list.getChildCount() == 0) {
            list.addView(text("暂无收藏歌曲", 14));
        }
    }

    void toggle() {
        if (player == null) {
            toast("请先选择一首歌曲");
            return;
        }

        if (player.isPlaying()) {
            player.pause();
            now.setText("已暂停");
        } else {
            player.start();
            now.setText("正在播放");
        }
    }

    void step(int direction) {
        if (tracks.isEmpty()) {
            toast("歌曲列表为空");
            return;
        }

        if (playMode == 2) {
            index = new Random().nextInt(tracks.size());
        } else {
            index += direction;

            if (index < 0) {
                index = tracks.size() - 1;
            }

            if (index >= tracks.size()) {
                index = 0;
            }
        }

        resolveAndPlay(tracks.get(index));
    }

    @Override
    protected void onActivityResult(
        int requestCode, int resultCode, Intent data
    ) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == 10 && resultCode == RESULT_OK
            && data != null) {

            Uri uri = data.getData();

            try {
                if (player != null) {
                    player.release();
                }

                player = new MediaPlayer();
                player.setDataSource(this, uri);

                player.setOnPreparedListener(mp -> {
                    mp.start();
                    now.setText("正在播放本地音乐");
                });

                player.prepareAsync();

            } catch (Exception e) {
                toast("本地音乐打开失败");
            }
        }
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        if (player != null) {
            player.release();
            player = null;
        }

        super.onDestroy();
    }
}
