/**
 * WebView Bridge — CleverTap integration for Cordova / Android WebView
 *
 * Architecture (mirrors the React Native webview-bridge.js pattern):
 *
 *   Web JS  ──postMessage(JSON)──►  Android @JavascriptInterface (CleverTapJSBridge.java)
 *                                       │
 *                                       ▼
 *                               CleverTap Android SDK
 *                                       │
 *              ◄── evaluateJavascript ──┘   (for Native Display callbacks)
 *
 * ── Outbound message types (JS → Java) ─────────────────────────────────────
 *   { type: "onUserLogin",                      data: { ...profile... } }
 *   { type: "profileSet",                       data: { ...profile... } }
 *   { type: "recordEvent",   eventName: "...",  data: { ...props...  } }
 *   { type: "getAllDisplayUnits"                                         }
 *   { type: "pushDisplayUnitViewedEventForID",  unitID: "..."            }
 *   { type: "pushDisplayUnitClickedEventForID", unitID: "..."            }
 *
 * ── Inbound callbacks (Java → JS via evaluateJavascript) ───────────────────
 *   window.WebViewBridge._onDisplayUnits([...units])   ← from CleverTapJSBridge / CTDisplayUnitListener
 */

(function (global) {
  'use strict';

  var BRIDGE_NAME = 'CleverTapBridge'; // Must match addJavascriptInterface() name in MainActivity

  // ─── Pending callbacks ────────────────────────────────────────────────────
  var _displayUnitCallbacks  = [];   // queued by getAllDisplayUnits()
  var _displayUnitListeners  = [];   // registered by onDisplayUnitsLoaded()

  // ─── Low-level send ───────────────────────────────────────────────────────

  function sendMessage(message) {
    var json = JSON.stringify(message);

    // ── Android native JavascriptInterface ──
    if (global[BRIDGE_NAME] && typeof global[BRIDGE_NAME].postMessage === 'function') {
      global[BRIDGE_NAME].postMessage(json);
      return;
    }

    // ── React Native WebView fallback ──
    if (global.ReactNativeWebView && typeof global.ReactNativeWebView.postMessage === 'function') {
      global.ReactNativeWebView.postMessage(json);
      return;
    }

    // ── Cordova exec fallback ──
    if (global.cordova && global.cordova.exec) {
      global.cordova.exec(
        function () {},
        function (err) { console.warn('[WebViewBridge] cordova.exec error:', err); },
        'CleverTapPlugin', 'postMessage', [json]
      );
      return;
    }

    console.warn('[WebViewBridge] No native bridge found. Message dropped:', message);
  }

  // ─────────────────────────────────────────────────────────────────────────
  // Public API
  // ─────────────────────────────────────────────────────────────────────────

  var WebViewBridge = {

    // ── User Profile ─────────────────────────────────────────────────────

    /**
     * Create / merge a named user profile on CleverTap.
     * Triggers CleverTapAPI.onUserLogin() on native side.
     * @param {Object} profile  e.g. { Name, Identity, Email, Phone, ... }
     */
    onUserLogin: function (profile) {
      console.log('[WebViewBridge] onUserLogin', profile);
      sendMessage({ type: 'onUserLogin', data: profile });
    },

    /**
     * Push additional profile properties without resetting identity.
     * Triggers CleverTapAPI.pushProfile() on native side.
     */
    profileSet: function (profile) {
      console.log('[WebViewBridge] profileSet', profile);
      sendMessage({ type: 'profileSet', data: profile });
    },

    // ── Events ───────────────────────────────────────────────────────────

    /**
     * Record a named event with optional properties.
     * Triggers CleverTapAPI.pushEvent() on native side.
     * @param {string} eventName
     * @param {Object} [eventData]
     */
    recordEvent: function (eventName, eventData) {
      console.log('[WebViewBridge] recordEvent', eventName, eventData);
      sendMessage({ type: 'recordEvent', eventName: eventName, data: eventData || {} });
    },

    // ── Native Display ────────────────────────────────────────────────────

    /**
     * Request all loaded Native Display units from CleverTap.
     * Triggers CleverTapAPI.getAllDisplayUnits() on native side.
     * Result is delivered asynchronously via callback.
     *
     * Per Cordova docs: CleverTap.getAllDisplayUnits(callback)
     *
     * @param {Function} callback  called with (units: Array) when data arrives
     */
    getAllDisplayUnits: function (callback) {
      console.log('[WebViewBridge] getAllDisplayUnits requested');
      if (typeof callback === 'function') {
        _displayUnitCallbacks.push(callback);
      }
      sendMessage({ type: 'getAllDisplayUnits' });
    },

    /**
     * Register a persistent listener for whenever display units are loaded
     * (fires both on initial load and on refresh).
     * Mirrors: document.addEventListener('onCleverTapDisplayUnitsLoaded', …)
     *
     * @param {Function} listener  called with (units: Array) on each load
     */
    onDisplayUnitsLoaded: function (listener) {
      if (typeof listener === 'function') {
        _displayUnitListeners.push(listener);
        console.log('[WebViewBridge] Native Display listener registered');
      }
    },

    /**
     * Record a "viewed" impression for a display unit.
     * Per Cordova docs: CleverTap.pushDisplayUnitViewedEventForID("unitID")
     *
     * @param {string} unitID
     */
    pushDisplayUnitViewedEventForID: function (unitID) {
      console.log('[WebViewBridge] pushDisplayUnitViewedEventForID', unitID);
      sendMessage({ type: 'pushDisplayUnitViewedEventForID', unitID: unitID });
    },

    /**
     * Record a "clicked" event for a display unit.
     * Per Cordova docs: CleverTap.pushDisplayUnitClickedEventForID("unitID")
     *
     * @param {string} unitID
     */
    pushDisplayUnitClickedEventForID: function (unitID) {
      console.log('[WebViewBridge] pushDisplayUnitClickedEventForID', unitID);
      sendMessage({ type: 'pushDisplayUnitClickedEventForID', unitID: unitID });
    },

    // ── Inbound callback (called by Java via evaluateJavascript) ──────────

    /**
     * Called by CleverTapJSBridge.java / MainActivity when display units arrive.
     * Do NOT call this directly — it is invoked by native code:
     *   webView.evaluateJavascript("window.WebViewBridge._onDisplayUnits([...])", null)
     *
     * @param {Array} units  serialized CleverTapDisplayUnit objects
     */
    _onDisplayUnits: function (units) {
      console.log('[WebViewBridge] _onDisplayUnits received', units ? units.length : 0, 'unit(s)');

      // Drain one-time callbacks (from getAllDisplayUnits)
      while (_displayUnitCallbacks.length > 0) {
        var cb = _displayUnitCallbacks.shift();
        try { cb(units); } catch (e) { console.warn('[WebViewBridge] callback error:', e); }
      }

      // Notify persistent listeners (from onDisplayUnitsLoaded)
      for (var i = 0; i < _displayUnitListeners.length; i++) {
        try { _displayUnitListeners[i](units); } catch (e) { console.warn('[WebViewBridge] listener error:', e); }
      }
    }
  };

  // Expose globally so Java's evaluateJavascript can reach _onDisplayUnits
  global.WebViewBridge = WebViewBridge;

}(window));
