package com.example.counterdemo;

import android.content.Context;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import com.clevertap.android.sdk.CleverTapAPI;
import com.clevertap.android.sdk.displayunits.model.CleverTapDisplayUnit;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;

/**
 * CleverTapJSBridge — Android @JavascriptInterface
 *
 * Receives JSON messages posted from webview_bridge.js and routes them
 * to the CleverTap Android SDK. Also supports Java→JS callbacks for
 * Native Display by calling webView.evaluateJavascript().
 *
 * Registered in MainActivity via:
 *   webView.addJavascriptInterface(new CleverTapJSBridge(this, webView), "CleverTapBridge");
 *
 * Message types handled:
 *   { "type": "onUserLogin",                    "data": {...} }
 *   { "type": "profileSet",                     "data": {...} }
 *   { "type": "recordEvent",  "eventName": "…", "data": {...} }
 *   { "type": "getAllDisplayUnits"                             }  ← Native Display
 *   { "type": "pushDisplayUnitViewedEventForID", "unitID": "…"}  ← Native Display
 *   { "type": "pushDisplayUnitClickedEventForID","unitID": "…"}  ← Native Display
 */
public class CleverTapJSBridge {

    private static final String TAG = "CleverTapJSBridge";

    private final Context context;
    private final WebView webView;   // needed for Java→JS callbacks

    public CleverTapJSBridge(Context context, WebView webView) {
        this.context = context.getApplicationContext();
        this.webView = webView;
    }

    // ─────────────────────────────────────────────────────────────────────
    // Entry point — called from webview_bridge.js → sendMessage()
    // ─────────────────────────────────────────────────────────────────────

    @JavascriptInterface
    public void postMessage(String jsonString) {
        Log.d(TAG, "RAW WEBVIEW DATA: " + jsonString);

        try {
            JSONObject message = new JSONObject(jsonString);
            String type = message.optString("type", "");

            switch (type) {

                // ── Profile & Events ──────────────────────────────────────
                case "onUserLogin":
                    handleOnUserLogin(message.getJSONObject("data"));
                    break;

                case "profileSet":
                    handleProfileSet(message.getJSONObject("data"));
                    break;

                case "recordEvent":
                    handleRecordEvent(
                            message.getString("eventName"),
                            message.optJSONObject("data")
                    );
                    break;

                // ── Native Display ────────────────────────────────────────
                case "getAllDisplayUnits":
                    handleGetAllDisplayUnits();
                    break;

                case "pushDisplayUnitViewedEventForID":
                    handlePushDisplayUnitViewedEventForID(message.getString("unitID"));
                    break;

                case "pushDisplayUnitClickedEventForID":
                    handlePushDisplayUnitClickedEventForID(message.getString("unitID"));
                    break;

                default:
                    Log.w(TAG, "Unknown message type: " + type);
            }

        } catch (JSONException e) {
            Log.e(TAG, "WebView bridge JSON parse error: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Profile & Event Handlers
    // ─────────────────────────────────────────────────────────────────────

    private void handleOnUserLogin(JSONObject data) {
        try {
            HashMap<String, Object> profile = jsonToMap(data);
            CleverTapAPI ct = CleverTapAPI.getDefaultInstance(context);
            if (ct != null) {
                ct.onUserLogin(profile);
                Log.d(TAG, "onUserLogin sent to CleverTap ✓");
            }
        } catch (Exception e) {
            Log.e(TAG, "handleOnUserLogin error: " + e.getMessage());
        }
    }

    private void handleProfileSet(JSONObject data) {
        try {
            HashMap<String, Object> profile = jsonToMap(data);
            CleverTapAPI ct = CleverTapAPI.getDefaultInstance(context);
            if (ct != null) {
                ct.pushProfile(profile);
                Log.d(TAG, "profileSet sent to CleverTap ✓");
            }
        } catch (Exception e) {
            Log.e(TAG, "handleProfileSet error: " + e.getMessage());
        }
    }

    private void handleRecordEvent(String eventName, JSONObject data) {
        try {
            CleverTapAPI ct = CleverTapAPI.getDefaultInstance(context);
            if (ct != null) {
                if (data != null && data.length() > 0) {
                    ct.pushEvent(eventName, jsonToMap(data));
                } else {
                    ct.pushEvent(eventName);
                }
                Log.d(TAG, "recordEvent '" + eventName + "' sent to CleverTap ✓");
            }
        } catch (Exception e) {
            Log.e(TAG, "handleRecordEvent error: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Native Display Handlers
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Fetches all loaded display units from CleverTap and pushes them
     * back to the WebView via window.WebViewBridge._onDisplayUnits([...]).
     *
     * Per Cordova docs: CleverTap.getAllDisplayUnits(callback)
     */
    private void handleGetAllDisplayUnits() {
        try {
            CleverTapAPI ct = CleverTapAPI.getDefaultInstance(context);
            if (ct == null) {
                pushDisplayUnitsToJS(new JSONArray());
                return;
            }

            ArrayList<CleverTapDisplayUnit> units = ct.getAllDisplayUnits();
            JSONArray jsonArray = serializeDisplayUnits(units);
            Log.d(TAG, "getAllDisplayUnits → " + jsonArray.length() + " unit(s)");
            pushDisplayUnitsToJS(jsonArray);

        } catch (Exception e) {
            Log.e(TAG, "handleGetAllDisplayUnits error: " + e.getMessage());
            pushDisplayUnitsToJS(new JSONArray());
        }
    }

    /**
     * Records a "viewed" impression for a display unit.
     * Per Cordova docs: CleverTap.pushDisplayUnitViewedEventForID("unitID")
     */
    private void handlePushDisplayUnitViewedEventForID(String unitID) {
        try {
            CleverTapAPI ct = CleverTapAPI.getDefaultInstance(context);
            if (ct != null) {
                ct.pushDisplayUnitViewedEventForID(unitID);
                Log.d(TAG, "pushDisplayUnitViewedEventForID '" + unitID + "' ✓");
            }
        } catch (Exception e) {
            Log.e(TAG, "handlePushDisplayUnitViewedEventForID error: " + e.getMessage());
        }
    }

    /**
     * Records a "clicked" event for a display unit.
     * Per Cordova docs: CleverTap.pushDisplayUnitClickedEventForID("unitID")
     */
    private void handlePushDisplayUnitClickedEventForID(String unitID) {
        try {
            CleverTapAPI ct = CleverTapAPI.getDefaultInstance(context);
            if (ct != null) {
                ct.pushDisplayUnitClickedEventForID(unitID);
                Log.d(TAG, "pushDisplayUnitClickedEventForID '" + unitID + "' ✓");
            }
        } catch (Exception e) {
            Log.e(TAG, "handlePushDisplayUnitClickedEventForID error: " + e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Java → JS: push display units back into the WebView
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Calls window.WebViewBridge._onDisplayUnits([...]) inside the WebView.
     * Must run on the main (UI) thread — webView.post() ensures that.
     */
    public void pushDisplayUnitsToJS(final JSONArray units) {
        final String js = "window.WebViewBridge && window.WebViewBridge._onDisplayUnits("
                + units.toString() + ")";
        webView.post(new Runnable() {
            @Override
            public void run() {
                webView.evaluateJavascript(js, null);
            }
        });
    }

    // ─────────────────────────────────────────────────────────────────────
    // Serialization helpers
    // ─────────────────────────────────────────────────────────────────────

    /**
     * Converts CleverTapDisplayUnit list to JSONArray.
     *
     * CleverTapDisplayUnit provides getJsonObject() which returns the full
     * raw JSON object as received from the CleverTap server.
     * Each unit's structure:
     *   {
     *     "unitID"  : "...",
     *     "bg"      : "#hex",
     *     "type"    : "image" | "simple" | ...,
     *     "contents": [ { "title": "...", "msg": "...", "media": "url", "action": {...} }, ... ]
     *   }
     */
    private JSONArray serializeDisplayUnits(ArrayList<CleverTapDisplayUnit> units) {
        JSONArray result = new JSONArray();
        if (units == null) return result;

        for (CleverTapDisplayUnit unit : units) {
            try {
                // getJsonObject() returns the raw JSONObject from CleverTap's server response
                JSONObject unitJson = unit.getJsonObject();
                if (unitJson != null) {
                    // Fix: Inject unitID so JS bridge can identify the unit for views/clicks
                    unitJson.put("unitID", unit.getUnitID());
                    result.put(unitJson);
                }
            } catch (Exception e) {
                Log.w(TAG, "Could not serialize display unit: " + e.getMessage());
            }
        }
        return result;
    }

    /** Converts a flat JSONObject to HashMap<String, Object> */
    private HashMap<String, Object> jsonToMap(JSONObject json) throws JSONException {
        HashMap<String, Object> map = new HashMap<>();
        Iterator<String> keys = json.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            map.put(key, json.get(key));
        }
        return map;
    }
}
