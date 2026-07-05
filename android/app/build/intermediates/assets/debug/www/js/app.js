document.addEventListener('deviceready', onDeviceReady, false);
document.addEventListener('DOMContentLoaded', onDeviceReady, false); // fallback for browser / Android WebView

var counterInterval = null;
var counterValue = 0;
var isRunning = false;

function onDeviceReady() {
  document.removeEventListener('DOMContentLoaded', onDeviceReady, false);
  startCounter();
}

// ── Counter ──────────────────────────────────────────────────

function startCounter() {
  isRunning = true;
  updateStatusUI();
  clearInterval(counterInterval);
  counterInterval = setInterval(function () {
    counterValue++;
    updateCounterDisplay();
  }, 1000);
}

function stopCounter() {
  isRunning = false;
  clearInterval(counterInterval);
  counterInterval = null;
  updateStatusUI();
}

function updateCounterDisplay() {
  var el = document.getElementById('counter-value');
  if (!el) return;
  el.textContent = counterValue;
  el.classList.remove('tick');
  void el.offsetWidth;
  el.classList.add('tick');
  setTimeout(function () { el.classList.remove('tick'); }, 150);
}

function updateStatusUI() {
  var ring    = document.getElementById('counter-ring');
  var label   = document.getElementById('status-label');
  var stopBtn = document.getElementById('btn-stop');
  if (!ring || !label || !stopBtn) return;

  if (isRunning) {
    ring.className      = 'counter-ring running';
    label.textContent   = 'COUNTING';
    label.className     = '';
    stopBtn.textContent = 'Stop';
    stopBtn.className   = 'btn btn-stop';
  } else {
    ring.className      = 'counter-ring stopped';
    label.textContent   = 'PAUSED';
    label.className     = 'stopped';
    stopBtn.textContent = 'Resume';
    stopBtn.className   = 'btn btn-stop resumed';
  }
}

// ── Button handlers ──────────────────────────────────────────

function handleStopResume() {
  if (isRunning) {
    stopCounter();

    // ── CleverTap: Create user profile when Stop is tapped ──────────────
    // Called via WebViewBridge → CleverTapJSBridge.java → CleverTapAPI.onUserLogin()
    WebViewBridge.onUserLogin({
      'Name'    : 'Counter Demo User',
      'Identity': 'counter_user_001',
      'Email'   : 'user@counterdemo.com',
      'Phone'   : '+910000000000',
      // Custom property: counter value at the time Stop was pressed
      'StoppedAtCount': counterValue
    });

  } else {
    startCounter();
  }
}

function handleThankYou() {
  window.location.href = 'thankyou.html';
}
