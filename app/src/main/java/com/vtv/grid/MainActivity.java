package com.vtv.grid;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {

    private WebView web;
    private String webUa = "";
    private boolean resumed = false;
    private boolean homePending = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        // Khung chứa nền đen; WebView luôn giữ tỉ lệ 16:9 và nằm giữa (điện thoại màn hình dài sẽ có viền đen, không bị cắt)
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        setContentView(root);
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b,
                                       int ol, int ot, int or, int ob) {
                fitWeb(r - l, b - t);
            }
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        // Các hàm dưới đây chỉ có từ Android 4.2 / 4.1: máy cũ hơn bỏ qua (Android 4.0 vốn cho phép sẵn)
        if (Build.VERSION.SDK_INT >= 17) s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        if (Build.VERSION.SDK_INT >= 16) {
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        }
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        webUa = s.getUserAgentString();

        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "AndroidBridge");
        web.loadUrl("file:///android_asset/index.html");
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.requestFocus();
    }

    private void fitWeb(int w, int h) {
        if (w <= 0 || h <= 0) return;
        int tw = w;
        int th = w * 9 / 16;
        if (th > h) {
            th = h;
            tw = h * 16 / 9;
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) web.getLayoutParams();
        if (lp.width != tw || lp.height != th) {
            lp.width = tw;
            lp.height = th;
            lp.gravity = Gravity.CENTER;
            web.setLayoutParams(lp);
        }
    }

    /** File channels.txt nằm ở: Android/data/com.vtv.grid/files/channels.txt trong bộ nhớ trong của box. */
    private File channelFile() {
        File dir = getExternalFilesDir(null);
        if (dir == null) dir = getFilesDir();
        return new File(dir, "channels.txt");
    }

    /** Lần chạy đầu chưa có file: chép file mẫu ra để người dùng thấy đúng thư mục cần đặt file. */
    private void ensureSampleFile() {
        File f = channelFile();
        if (f.exists()) return;
        try {
            InputStream in = getAssets().open("channels.txt");
            OutputStream out = new FileOutputStream(f);
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            in.close();
        } catch (Exception ignored) {
        }
    }

    private class Bridge {
        @JavascriptInterface
        public String readChannels() {
            try {
                ensureSampleFile();
                InputStream in = new java.io.FileInputStream(channelFile());
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                return bo.toString("UTF-8");
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public String getPath() {
            return channelFile().getAbsolutePath();
        }

        @JavascriptInterface
        public void exit() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    finish();
                }
            });
        }

        /** true nếu app này đang là launcher mặc định (khi đó phím Back ở màn hình chọn kênh không thoát app). */
        @JavascriptInterface
        public boolean isDefaultHome() {
            try {
                Intent h = new Intent(Intent.ACTION_MAIN);
                h.addCategory(Intent.CATEGORY_HOME);
                ResolveInfo ri = getPackageManager().resolveActivity(h, PackageManager.MATCH_DEFAULT_ONLY);
                return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void openSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (Exception e) {
                        android.widget.Toast.makeText(MainActivity.this, "Không mở được Cài đặt", android.widget.Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        @JavascriptInterface
        public void openApps() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    startActivity(new Intent(MainActivity.this, AppsActivity.class));
                }
            });
        }

        /** Mở danh sách ứng dụng ở chế độ chọn "ứng dụng nhanh". */
        @JavascriptInterface
        public void pickQuick() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    startActivity(new Intent(MainActivity.this, AppsActivity.class).putExtra(AppsActivity.EXTRA_PICK, true));
                }
            });
        }

        /** Trả về JSON {"label":"..."} của ứng dụng nhanh, hoặc chuỗi rỗng nếu chưa chọn. */
        @JavascriptInterface
        public String getQuickApp() {
            try {
                String[] q = AppsActivity.getQuick(MainActivity.this);
                if (q == null) return "";
                return new org.json.JSONObject().put("label", AppsActivity.quickLabel(MainActivity.this, q)).toString();
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public String getQuickIcon() {
            String[] q = AppsActivity.getQuick(MainActivity.this);
            return q == null ? "" : AppsActivity.quickIconData(MainActivity.this, q);
        }

        @JavascriptInterface
        public void launchQuick() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    String[] q = AppsActivity.getQuick(MainActivity.this);
                    if (q != null) AppsActivity.launch(MainActivity.this, q[0], q[1]);
                }
            });
        }

        /**
         * Gọi API (POST JSON) bằng Java, không qua WebView nên không bị ràng buộc CORS / phiên bản WebView.
         * Kết quả trả về trang web qua window.nativeApiResult(token, mãHTTP, nộiDung, lỗi); mãHTTP = 0 nếu lỗi mạng.
         */
        @JavascriptInterface
        public void apiPost(final String token, final String url, final String body) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    Api.Result r = Api.post(url, body, webUa);
                    final String call = "window.nativeApiResult&&window.nativeApiResult("
                            + org.json.JSONObject.quote(token) + "," + r.status + ","
                            + org.json.JSONObject.quote(r.text) + "," + org.json.JSONObject.quote(r.err) + ")";
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            js(call);
                        }
                    });
                }
            }).start();
        }

        /** Box đã có kết nối mạng chưa (Wi-Fi / dây LAN đã nhận địa chỉ IP). Không hỏi được thì coi như có, để thử gọi thật. */
        @JavascriptInterface
        public boolean isOnline() {
            try {
                android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                        getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
                if (cm == null) return true;
                android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
                return ni != null && ni.isConnected();
            } catch (Throwable t) {
                return true;
            }
        }

        /** Launcher đang hiện trên màn hình (không bị Cài đặt / ứng dụng khác che). */
        @JavascriptInterface
        public boolean isForeground() {
            return resumed;
        }

        /** Link của kênh xem lần trước (rỗng nếu chưa có). */
        @JavascriptInterface
        public String getLast() {
            try {
                return getSharedPreferences("state", android.content.Context.MODE_PRIVATE).getString("last", "");
            } catch (Throwable t) {
                return "";
            }
        }

        @JavascriptInterface
        public void setLast(String v) {
            try {
                getSharedPreferences("state", android.content.Context.MODE_PRIVATE)
                        .edit().putString("last", v == null ? "" : v).apply();
            } catch (Throwable ignored) {
            }
        }
    }

    /** Chạy một đoạn JavaScript trong trang. Android 4.4+ dùng evaluateJavascript; máy cũ hơn dùng javascript: URL. */
    private void js(String code) {
        if (web == null) return;
        if (Build.VERSION.SDK_INT >= 19) {
            web.evaluateJavascript(code, null);
        } else {
            // bọc hàm để không trả về giá trị (nếu không WebView sẽ thay cả trang bằng giá trị đó)
            web.loadUrl("javascript:(function(){try{" + android.net.Uri.encode(code) + "}catch(e){}})();");
        }
    }

    /** Đổi mã phím Android sang mã phím web (keyCode của JavaScript); 0 nếu không phải phím cần chuyển. */
    private static int toWebKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: return 38;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 40;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 37;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 39;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER: return 13;
            case KeyEvent.KEYCODE_MENU: return 82;
            case KeyEvent.KEYCODE_PAGE_UP: return 33;
            case KeyEvent.KEYCODE_PAGE_DOWN: return 34;
        }
        if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) return 48 + (k - KeyEvent.KEYCODE_0);
        if (k >= KeyEvent.KEYCODE_NUMPAD_0 && k <= KeyEvent.KEYCODE_NUMPAD_9) return 48 + (k - KeyEvent.KEYCODE_NUMPAD_0);
        return 0;
    }

    // Phím Back và CH+/CH- được xử lý ở đây rồi chuyển vào trang web; các phím khác (mũi tên, OK, số) WebView tự nhận.
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) js("window.nativeBack&&window.nativeBack()");
            return true;
        }
        int wk = toWebKey(k);
        if (wk > 0) {
            int act = e.getAction();
            if (act == KeyEvent.ACTION_DOWN) {
                js("window.nativeKey&&window.nativeKey(true," + wk + "," + (e.getRepeatCount() > 0) + ")");
            } else if (act == KeyEvent.ACTION_UP) {
                js("window.nativeKey&&window.nativeKey(false," + wk + ",false)");
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                js("window.nativeZap&&window.nativeZap(" + (k == KeyEvent.KEYCODE_CHANNEL_UP ? 1 : -1) + ")");
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        web.onPause();
    }

    /** Bấm phím Home (khi app là launcher): phát lại kênh VTV1. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_HOME)) {
            if (resumed) {
                js("window.nativeHome&&window.nativeHome()");
            } else {
                homePending = true; // đang ở nền: chờ onResume rồi mới chạy
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        web.onResume();
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.requestFocus();
        js("window.nativeRefresh&&window.nativeRefresh()");
        if (homePending) {
            homePending = false;
            js("window.nativeHome&&window.nativeHome()");
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.removeJavascriptInterface("AndroidBridge");
            web.destroy();
        }
        super.onDestroy();
    }
}
