// Auto-detect local vs production (GitHub Pages -> Render backend)
const IS_LOCAL = ["localhost", "127.0.0.1", ""].includes(window.location.hostname);
const API_ORIGIN = window.MEDCHAIN_API_ORIGIN || (IS_LOCAL ? "http://localhost:8081" : "https://securemedchain-backend.onrender.com");
const API_BASE = API_ORIGIN + "/api/auth";

function getToken() { return localStorage.getItem("mc_token"); }
function getRole() { return localStorage.getItem("mc_role"); }
function getUsername() { return localStorage.getItem("mc_username"); }
function getFullName() { return localStorage.getItem("mc_fullName"); }

async function handleJsonResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.message || "Request failed.");
  }
  return data;
}

// ---- Generic authenticated request (used by dashboards) ----
async function apiRequest(path, { method = "GET", body, auth = true } = {}) {
  const headers = { "Content-Type": "application/json" };
  if (auth) {
    const token = getToken();
    if (token) headers["Authorization"] = token;
  }

  const res = await fetch(API_ORIGIN + path, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });

  if (res.status === 401) {
    localStorage.removeItem("mc_token");
    localStorage.removeItem("mc_role");
    window.location.replace("login.html");
    throw new Error("Unauthorized");
  }

  if (!res.ok) {
    let msg = "Request failed";
    try { msg = (await res.json()).message || msg; } catch (e) {}
    throw new Error(msg);
  }

  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

// ---- Mobile OTP ----
async function apiSendOtp(mobile) {
  const res = await fetch(`${API_BASE}/send-otp`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ mobile }),
  });
  return handleJsonResponse(res);
}

async function apiVerifyOtp(mobile, otp) {
  const res = await fetch(`${API_BASE}/verify-otp`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ mobile, otp }),
  });
  return handleJsonResponse(res);
}

// ---- Email OTP ----
async function apiSendEmailOtp(email) {
  const res = await fetch(`${API_BASE}/send-email-otp`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email }),
  });
  return handleJsonResponse(res);
}

async function apiVerifyEmailOtp(email, otp) {
  const res = await fetch(`${API_BASE}/verify-email-otp`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email, otp }),
  });
  return handleJsonResponse(res);
}

// ---- Register (multipart, includes profile picture) ----
async function apiRegisterWithPhoto(formData) {
  const res = await fetch(`${API_BASE}/register`, {
    method: "POST",
    body: formData,
  });
  return handleJsonResponse(res);
}

// ---- Register (JSON direct) ----
async function apiRegisterJson(data) {
  const res = await fetch(`${API_BASE}/register`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(data),
  });
  return handleJsonResponse(res);
}

// ---- Login ----
async function apiLogin(username, password, role) {
  const res = await fetch(`${API_BASE}/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ username, password, role }),
  });
  return handleJsonResponse(res);
}

// ---- Logout ----
async function apiLogout() {
  try { await apiRequest("/api/auth/logout", { method: "POST" }); } catch (e) {}
  localStorage.removeItem("mc_token");
  localStorage.removeItem("mc_role");
  localStorage.removeItem("mc_username");
  localStorage.removeItem("mc_fullName");
  window.location.replace("login.html");
}/* DEMO_OTP_PATCH */
(function () {
  function showDemo(data, inputId) {
    if (data && data.demoOtp) {
      setTimeout(function () {
        var el = document.getElementById(inputId);
        if (el) { el.value = data.demoOtp; el.dispatchEvent(new Event("input", { bubbles: true })); }
      }, 150);
      alert("Demo OTP: " + data.demoOtp);
    }
    return data;
  }
  async function sendDemo(path, body, inputId, failMsg) {
    const res = await fetch(API_BASE + path, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) });
    const data = await res.json().catch(function () { return {}; });
    if (!res.ok) throw new Error(data.error || data.message || failMsg);
    return showDemo(data, inputId);
  }
  apiSendOtp = function (mobile) { return sendDemo("/send-otp", { mobile: mobile }, "mobileOtp", "Failed to send OTP."); };
  apiSendEmailOtp = function (email) { return sendDemo("/send-email-otp", { email: email }, "emailOtp", "Failed to send OTP."); };
})();