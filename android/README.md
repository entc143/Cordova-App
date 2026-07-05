# CounterDemo — CleverTap Hybrid Integration

This project is a hybrid Android application that demonstrates how to integrate the **CleverTap Android SDK** into a local WebView-based app (Cordova-style). It features a custom JavaScript-to-Native bridge to route events and user profile updates to CleverTap, as well as a full implementation of **Native Display** campaigns.

---

## 1. Project Structure

```text
android/
├── app/
│   ├── src/main/
│   │   ├── java/com/example/counterdemo/
│   │   │   ├── MainActivity.java        # Native Activity & Display Unit Listener
│   │   │   └── CleverTapJSBridge.java   # Native @JavascriptInterface Bridge
│   │   ├── assets/www/
│   │   │   ├── index.html               # Main UI (Counter)
│   │   │   ├── thankyou.html            # Native Display UI
│   │   │   ├── js/
│   │   │   │   ├── app.js               # App logic & event triggering
│   │   │   │   └── webview_bridge.js    # JS side of the communication bridge
│   │   │   └── css/style.css            # UI Styling
│   │   └── AndroidManifest.xml          # SDK Config & Permissions
│   └── build.gradle                     # SDK Dependencies (SDK v7.0.0)
└── README.md
```

---

## 2. File & Method Details

### 📱 Native Android Components (Java)

#### `MainActivity.java`
The main entry point that hosts the WebView and coordinates between the SDK and the Web UI.
*   **`onCreate()`**: Initializes the CleverTap SDK, registers lifecycle callbacks, configures the WebView (JS, DOM Storage), and registers the `CleverTapBridge` interface.
*   **`onDisplayUnitsLoaded(units)`**: A listener callback from the CleverTap SDK. It triggers whenever new Native Display units are fetched from the server, serializes them to JSON, and pushes them to the WebView.
*   **`serializeUnitsForJS(units)`**: Helper to convert SDK objects to JSON, ensuring `unitID` is injected for tracking.
*   **`onBackPressed()`**: Handles WebView back-navigation.

#### `CleverTapJSBridge.java`
The communication hub that receives messages from JavaScript and executes native CleverTap SDK commands.
*   **`postMessage(jsonString)`**: The primary interface for JS. It parses incoming JSON types (`onUserLogin`, `recordEvent`, etc.) and routes them to specific handlers.
*   **`handleOnUserLogin(data)`**: Creates or identifies a user profile in CleverTap.
*   **`handleRecordEvent(name, data)`**: Logs a custom event with properties.
*   **`handleGetAllDisplayUnits()`**: Manually fetches all currently cached Native Display units from the SDK and returns them to JS.
*   **`handlePushDisplayUnitViewedEventForID(id)`**: Notifies the SDK that a specific Native Display unit was seen by the user.
*   **`handlePushDisplayUnitClickedEventForID(id)`**: Notifies the SDK that a specific Native Display unit was clicked.
*   **`pushDisplayUnitsToJS(units)`**: Executes `evaluateJavascript` to call the callback function inside the WebView.

---

### 🌐 Web Components (HTML/JS)

#### `webview_bridge.js`
A wrapper library that simplifies communication with the native bridge.
*   **`onUserLogin(profile)`**: Routes user data to the native bridge.
*   **`recordEvent(name, data)`**: Sends events to the native bridge.
*   **`getAllDisplayUnits(callback)`**: Requests cached banners and executes the callback when data returns.
*   **`onDisplayUnitsLoaded(listener)`**: Registers a persistent listener for any future Native Display updates (e.g., when new data arrives from the server).
*   **`_onDisplayUnits(units)`**: The internal callback invoked by Java. It drains the pending callback queue and notifies listeners.

#### `app.js`
Main application logic for the Counter Demo.
*   **`startCounter() / stopCounter()`**: Manages the UI timer.
*   **`handleStopResume()`**: Triggers a `onUserLogin` call via the bridge when the user stops the counter, passing the current count as a custom profile property.
*   **`handleThankYou()`**: Navigates to the Thank You screen.

#### `thankyou.html`
A specialized screen that renders CleverTap personalized content.
*   **App Native Display**: Renders banner cards fetched via the Android SDK Bridge. It handles complex data mapping (SDK 7.0 structures) for titles, messages, and images.
*   **Web Native Display**: Initializes the CleverTap Web SDK and uses `clevertap.event.push` to trigger web-specific Native Display campaigns (Key-Value pairs or Banners) targeting the `Thank You` event.

---

## 3. Integration Highlights
1.  **Identity Management**: Identity is established in `app.js` using the `Identity` key via the bridge.
2.  **Display Mapping**: The app handles the v7.0 SDK change where `title` and `message` are returned as objects (`{ text: "..." }`) instead of raw strings.
3.  **Cross-Platform Triggering**: The `Thank You` event is recorded in both the Android SDK (for app banners) and Web SDK (for web slots) to ensure all campaign types render correctly in the hybrid view.
