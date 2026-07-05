package com.example.counterdemo;

import android.os.Bundle;
import android.util.Log;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.appcompat.app.AppCompatActivity;

import com.clevertap.android.sdk.ActivityLifecycleCallback;
import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.displayunits.DisplayUnitListener;
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * MainActivity
 *
 * Loads the Cordova web app in a full-screen WebView and wires up:
 *  1. CleverTap Android SDK (credentials from AndroidManifest.xml)
 *  2. CleverTapJSBridge — @JavascriptInterface for WebView ↔ CleverTap calls
 *  3. DisplayUnitListener — pushes Native Display units to WebView when loaded
 */
public class MainActivity extends AppCompatActivity implements DisplayUnitListener {

    private static final String TAG = "MainActivity";

    private WebView webView;
    private CleverTapJSBridge jsBridge;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // ── CleverTap: must be called before super.onCreate ──────────────
        CleverTapAPI.setDebugLevel(3);
        ActivityLifecycleCallback.register(getApplication());

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webview);

        // ── WebView settings ─────────────────────────────────────────────
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        // Enable Chrome DevTools remote debugging (debug builds only)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
            WebView.setWebContentsDebuggingEnabled(true);
        }

        // ── Register CleverTap JS Bridge ─────────────────────────────────
        // Pass webView so the bridge can call evaluateJavascript() for callbacks
        jsBridge = new CleverTapJSBridge(this, webView);
        webView.addJavascriptInterface(jsBridge, "CleverTapBridge");

        // ── Keep all file:// navigation inside the WebView ───────────────
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url.startsWith("file://")) {
                    view.loadUrl(url);
                    return true;
                }
                return false;
            }
        });

        // ── CleverTap: get instance and register Native Display listener ──
        CleverTapAPI cleverTap = CleverTapAPI.getDefaultInstance(this);
        if (cleverTap != null) {
            // DisplayUnitListener: fires onDisplayUnitsLoaded() when
            // CleverTap fetches Native Display units from the server
            cleverTap.setDisplayUnitListener(this);
            Log.d(TAG, "CleverTap initialized + Native Display listener registered ✓");
        } else {
            Log.e(TAG, "CleverTapAPI instance is null — check credentials in AndroidManifest");
        }

        webView.loadUrl("file:///android_asset/www/index.html");
    }

    // ─────────────────────────────────────────────────────────────────────
    // DisplayUnitListener
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Called by CleverTap SDK when Native Display units are fetched from server.
     * Mirrors the Cordova JS event: document.addEventListener('onCleverTapDisplayUnitsLoaded', …)
     *
     * We serialize the units and push them to the WebView via:
     *   window.WebViewBridge._onDisplayUnits([...])  ← handled in webview_bridge.js
     */
    @Override
    public void onDisplayUnitsLoaded(ArrayList<CleverTapDisplayUnit> units) {
        Log.d(TAG, "onDisplayUnitsLoaded: " + (units != null ? units.size() : 0) + " unit(s)");

        if (jsBridge != null) {
            // Reuse bridge's serialization helper and push to JS
            try {
                jsBridge.pushDisplayUnitsToJS(serializeUnitsForJS(units));
            } catch (Exception e) {
                Log.e(TAG, "Failed to push display units to JS: " + e.getMessage());
            }
        }
    }

    /** 
     * Serialize ArrayList<CleverTapDisplayUnit> to JSONArray.
     * We explicitly inject unitID so the JS bridge can track views/clicks.
     */
    private JSONArray serializeUnitsForJS(ArrayList<CleverTapDisplayUnit> units) {
        JSONArray arr = new JSONArray();
        if (units == null) return arr;
        for (CleverTapDisplayUnit unit : units) {
            try {
                JSONObject obj = unit.getJsonObject();
                if (obj != null) {
                    // Fix: Inject unitID into the JSON object
                    obj.put("unitID", unit.getUnitID());
                    arr.put(obj);
                }
            } catch (Exception e) {
                Log.w(TAG, "Could not serialize unit: " + e.getMessage());
            }
        }
        return arr;
    }

    // ─────────────────────────────────────────────────────────────────────

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
