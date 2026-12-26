/**
 * online-exam — 全局 JavaScript 工具库
 * 提供 API 封装、Toast、模态框、确认框、日期格式化、动画等通用能力
 */

/* ========== 主题切换 ========== */
(function () {
  const THEME_KEY = "examhub-theme";
  const LIGHT = "light";
  const DARK = "dark";

  function getTheme() {
    return localStorage.getItem(THEME_KEY) || LIGHT;
  }

  function applyTheme(theme) {
    const html = document.documentElement;
    html.setAttribute("data-theme", theme);
    const icon = document.querySelector("#themeToggle .theme-icon");
    if (icon) {
      icon.textContent = theme === LIGHT ? "🌙" : "☀️";
    }
  }

  function toggleTheme() {
    const current = getTheme();
    const next = current === LIGHT ? DARK : LIGHT;
    localStorage.setItem(THEME_KEY, next);
    applyTheme(next);
  }

  // 页面加载时恢复主题
  applyTheme(getTheme());

  // 绑定切换按钮
  document.addEventListener("DOMContentLoaded", function () {
    const btn = document.getElementById("themeToggle");
    if (btn) {
      btn.addEventListener("click", toggleTheme);
    }
  });
})();

(function () {
  "use strict";

  /* ========== API 封装 ========== */
  const API_BASE = "/api";

  /**
   * 通用请求
   */
  async function request(url, options = {}) {
    const token = localStorage.getItem("token");
    const config = {
      headers: {
        "Content-Type": "application/json",
        ...(token ? { Authorization: "Bearer " + token } : {}),
        ...options.headers,
      },
      ...options,
    };
    if (config.body && typeof config.body === "object" && !(config.body instanceof FormData)) {
      config.body = JSON.stringify(config.body);
    }

    let resp;
    try {
      resp = await fetch(API_BASE + url, config);
    } catch (e) {
      Toast.error("网络请求失败，请检查连接");
      throw e;
    }

    if (resp.status === 401) {
      localStorage.removeItem("token");
      localStorage.removeItem("user");
      window.location.href = "/auth/login";
      throw new Error("Unauthorized");
    }

    const data = await resp.json();
    if (data.code && data.code !== 200) {
      throw new Error(data.message || "请求失败");
    }
    return data;
  }

  window.api = {
    get(url, params) {
      const query = params
        ? "?" + new URLSearchParams(
            Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== "")
          ).toString()
        : "";
      return request(url + query, { method: "GET" });
    },
    post(url, body) {
      return request(url, { method: "POST", body });
    },
    put(url, body) {
      return request(url, { method: "PUT", body });
    },
    delete(url) {
      return request(url, { method: "DELETE" });
    },
  };

  /* ========== Toast 提示 ========== */
  function ensureToastContainer() {
    let c = document.querySelector(".toast-container");
    if (!c) {
      c = document.createElement("div");
      c.className = "toast-container";
      document.body.appendChild(c);
    }
    return c;
  }

  const Toast = {
    show(msg, type) {
      const container = ensureToastContainer();
      const el = document.createElement("div");
      el.className = "toast toast-" + type;
      el.textContent = msg;
      container.appendChild(el);
      setTimeout(function () {
        if (el.parentNode) el.parentNode.removeChild(el);
      }, 3100);
    },
    success(msg) { this.show(msg, "success"); },
    error(msg) { this.show(msg, "error"); },
    warning(msg) { this.show(msg, "warning"); },
    info(msg) { this.show(msg, "info"); },
  };
  window.Toast = Toast;

  /* ========== 模态框 ========== */
  const Modal = {
    open(idOrHtml) {
      let overlay;
      if (typeof idOrHtml === "string" && idOrHtml.startsWith("#")) {
        overlay = document.querySelector(idOrHtml);
      } else if (typeof idOrHtml === "string") {
        // HTML string
        overlay = document.createElement("div");
        overlay.className = "modal-overlay";
        overlay.innerHTML = idOrHtml;
        document.body.appendChild(overlay);
        // bind close
        overlay.querySelector(".modal-close")?.addEventListener("click", function () { overlay.remove(); });
        overlay.addEventListener("click", function (e) {
          if (e.target === overlay) overlay.remove();
        });
      }
      if (overlay) {
        overlay.classList.remove("hidden");
        setTimeout(function () {
          const modal = overlay.querySelector(".modal");
          if (modal) modal.style.animation = "none";
          void modal?.offsetWidth;
          if (modal) modal.style.animation = "";
        }, 0);
      }
      return overlay;
    },
    close(selector) {
      const overlay = document.querySelector(selector);
      if (overlay) overlay.classList.add("hidden");
    },
    remove(selector) {
      const overlay = document.querySelector(selector);
      if (overlay) overlay.remove();
    },
  };
  window.Modal = Modal;

  /* ========== 确认对话框 ========== */
  function confirm(msg, title = "确认操作") {
    return new Promise(function (resolve) {
      const html = `
        <div class="modal">
          <div class="modal-header">
            <h3>${title}</h3>
            <button class="modal-close">&times;</button>
          </div>
          <p style="color:var(--text-secondary);line-height:1.7;">${msg}</p>
          <div class="modal-footer">
            <button class="btn btn-outline" data-action="cancel">取消</button>
            <button class="btn btn-primary" data-action="confirm">确认</button>
          </div>
        </div>
      `;
      const overlay = Modal.open(html);
      overlay.querySelector("[data-action='confirm']").addEventListener("click", function () {
        overlay.remove();
        resolve(true);
      });
      overlay.querySelector("[data-action='cancel']").addEventListener("click", function () {
        overlay.remove();
        resolve(false);
      });
      overlay.querySelector(".modal-close").addEventListener("click", function () {
        overlay.remove();
        resolve(false);
      });
    });
  }
  window.confirm = confirm;
  window.Confirm = confirm;

  /* ========== 日期格式化 ========== */
  function formatDate(dateStr, fmt = "YYYY-MM-DD HH:mm") {
    if (!dateStr) return "--";
    const d = new Date(dateStr);
    if (isNaN(d.getTime())) return "--";
    const pad = n => String(n).padStart(2, "0");
    return fmt
      .replace("YYYY", d.getFullYear())
      .replace("MM", pad(d.getMonth() + 1))
      .replace("DD", pad(d.getDate()))
      .replace("HH", pad(d.getHours()))
      .replace("mm", pad(d.getMinutes()))
      .replace("ss", pad(d.getSeconds()));
  }
  window.formatDate = formatDate;

  function timeAgo(dateStr) {
    if (!dateStr) return "--";
    const now = Date.now();
    const then = new Date(dateStr).getTime();
    const diff = now - then;
    const min = Math.floor(diff / 60000);
    const hr = Math.floor(diff / 3600000);
    const day = Math.floor(diff / 86400000);
    if (min < 1) return "刚刚";
    if (min < 60) return min + "分钟前";
    if (hr < 24) return hr + "小时前";
    if (day < 30) return day + "天前";
    return formatDate(dateStr, "YYYY-MM-DD");
  }
  window.timeAgo = timeAgo;

  /* ========== 数字跳动动画 ========== */
  function animateNumber(el, target, duration = 800) {
    const start = parseFloat(el.textContent.replace(/[^0-9.]/g, "")) || 0;
    const startTime = performance.now();
    const isInt = Number.isInteger(target);
    function step(now) {
      const elapsed = now - startTime;
      const progress = Math.min(elapsed / duration, 1);
      const eased = 1 - Math.pow(1 - progress, 3);
      const current = start + (target - start) * eased;
      el.textContent = isInt ? Math.round(current).toLocaleString() : current.toFixed(1);
      if (progress < 1) requestAnimationFrame(step);
    }
    requestAnimationFrame(step);
  }
  window.animateNumber = animateNumber;

  /* ========== 倒计时 ========== */
  function startCountdown(el, targetDate, onEnd) {
    function tick() {
      const now = Date.now();
      const remaining = new Date(targetDate).getTime() - now;
      if (remaining <= 0) {
        el.textContent = "00:00:00";
        if (onEnd) onEnd();
        return;
      }
      const h = Math.floor(remaining / 3600000);
      const m = Math.floor((remaining % 3600000) / 60000);
      const s = Math.floor((remaining % 60000) / 1000);
      el.textContent =
        String(h).padStart(2, "0") +
        ":" +
        String(m).padStart(2, "0") +
        ":" +
        String(s).padStart(2, "0");

      if (remaining < 300000) {
        el.classList.add("countdown-warn");
      }
    }
    tick();
    const timer = setInterval(tick, 1000);
    return timer;
  }
  window.startCountdown = startCountdown;

  /* ========== 获取当前用户 ========== */
  function getCurrentUser() {
    const raw = localStorage.getItem("user");
    try {
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  }
  window.getCurrentUser = getCurrentUser;

  function isTeacher() {
    const u = getCurrentUser();
    return u && u.role === "teacher";
  }
  window.isTeacher = isTeacher;

  /* ========== 退出登录 ========== */
  function logout() {
    localStorage.removeItem("token");
    localStorage.removeItem("user");
    window.location.href = "/auth/login";
  }
  window.logout = logout;

  /* ========== 防抖/节流 ========== */
  function debounce(fn, delay = 300) {
    let timer;
    return function (...args) {
      clearTimeout(timer);
      timer = setTimeout(() => fn.apply(this, args), delay);
    };
  }
  window.debounce = debounce;

  /* ========== HTML 转义 ========== */
  function escapeHtml(str) {
    const div = document.createElement("div");
    div.textContent = str;
    return div.innerHTML;
  }
  window.escapeHtml = escapeHtml;
})();
