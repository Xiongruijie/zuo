const state = {
  captchaId: null,
  me: null,
  users: [],
  categories: [],
  events: [],
  editingEventId: null,
  charts: {},
  leaderboards: [],
  warningConfig: null,
  warningPromptDigest: "",
  dashboard: {
    selectedDept: "",
    selectedUserId: "",
    leaderboardDeptA: "",
    leaderboardDeptB: "",
  },
};

const toast = document.getElementById("toast");

function showToast(message, isError = false) {
  if (!toast) return;
  toast.textContent = message || (isError ? "操作失败" : "操作成功");
  toast.style.background = isError ? "#dc2626" : "#0f172a";
  toast.classList.add("show");
  setTimeout(() => toast.classList.remove("show"), 2200);
}

async function api(url, options = {}) {
  const opts = { ...options };
  opts.headers = opts.headers || {};
  if (opts.body && !(opts.body instanceof FormData)) {
    opts.headers["Content-Type"] = "application/json";
    opts.body = JSON.stringify(opts.body);
  }

  const response = await fetch(url, opts);
  const json = await response.json().catch(() => ({ success: false, message: "服务异常" }));
  if (!response.ok || json.success === false) {
    throw new Error(json.message || "请求失败");
  }
  return json.data;
}

async function getMe() {
  const response = await fetch("/api/auth/me");
  const json = await response.json().catch(() => ({ success: false }));
  if (!response.ok || json.success === false) return null;
  return json.data;
}

function roleCodeLabel(role) {
  if (role === "ROOT_ADMIN") return "党总支管理员";
  if (role === "BRANCH_ADMIN") return "科室管理员";
  if (role === "DEPT_LEADER") return "科室领导";
  if (role === "STAFF") return "普通员工";
  return role || "-";
}

function isRootAdmin() {
  return state.me && state.me.role === "ROOT_ADMIN";
}

function isDeptAdmin() {
  return state.me && state.me.role === "BRANCH_ADMIN";
}

function canManageSystem() {
  return isRootAdmin() || isDeptAdmin();
}

function canManageEvents() {
  return isRootAdmin() || isDeptAdmin();
}

function canViewLeaderboard() {
  return isRootAdmin() || isDeptAdmin();
}

function canUpdateWarningStatus() {
  if (!state.me) return false;
  return state.me.role === "ROOT_ADMIN" || state.me.role === "BRANCH_ADMIN" || state.me.role === "DEPT_LEADER";
}

function setActiveSection(id) {
  document.querySelectorAll(".nav-btn").forEach(btn => btn.classList.toggle("active", btn.dataset.section === id));
  document.querySelectorAll(".page").forEach(page => page.classList.toggle("active", page.id === id));
}

async function openSection(id) {
  setActiveSection(id);
  if (id === "dashboard") await loadDashboard();
  if (id === "data") await loadEvents();
  if (id === "warnings") await loadWarnings();
  if (id === "query") await loadQuery();
  if (id === "system") await loadSystem();
  resizeCharts();
}

function setLoginVisible(visible) {
  document.getElementById("loginView").classList.toggle("hidden", !visible);
  document.getElementById("appView").classList.toggle("hidden", visible);
}

async function loadCaptcha() {
  try {
    const data = await api("/api/auth/captcha");
    state.captchaId = data.captchaId;
    document.getElementById("captchaChallenge").textContent = data.challenge;
  } catch (e) {
    showToast(e.message, true);
  }
}

async function loginSubmit(e) {
  e.preventDefault();
  try {
    const user = await api("/api/auth/login", {
      method: "POST",
      body: {
        username: document.getElementById("username").value.trim(),
        password: document.getElementById("password").value,
        captchaId: state.captchaId,
        captchaCode: document.getElementById("captchaCode").value.trim(),
      },
    });
    state.me = user;
    await afterLogin();
    showToast("登录成功");
  } catch (err) {
    showToast(err.message, true);
    await loadCaptcha();
  }
}

async function logout() {
  const btn = document.getElementById("logoutBtn");
  if (btn && btn.dataset.loading === "1") return;
  if (btn) {
    btn.dataset.loading = "1";
    btn.disabled = true;
  }
  try {
    await Promise.race([
      api("/api/auth/logout", { method: "POST" }).catch(() => null),
      new Promise(resolve => setTimeout(resolve, 2500)),
    ]);
  } finally {
    state.me = null;
    state.editingEventId = null;
    setLoginVisible(true);
    await loadCaptcha();
    if (btn) {
      btn.dataset.loading = "0";
      btn.disabled = false;
    }
  }
}

window.logout = logout;

function initCharts() {
  if (!window.echarts) {
    showToast("ECharts 加载失败，请检查前端静态资源", true);
  }
}

function getOrCreateChart(chartId) {
  const el = document.getElementById(chartId);
  if (!el || !window.echarts) return null;
  if (!state.charts[chartId]) {
    state.charts[chartId] = echarts.init(el);
  }
  return state.charts[chartId];
}

function disposeUnusedCharts(keepIds) {
  Object.keys(state.charts).forEach(chartId => {
    if (!keepIds.includes(chartId)) {
      const ins = state.charts[chartId];
      if (ins && !ins.isDisposed()) ins.dispose();
      delete state.charts[chartId];
    }
  });
}

function resizeCharts() {
  Object.values(state.charts).forEach(chart => {
    if (chart && !chart.isDisposed()) chart.resize();
  });
}

function renderTrend(seriesRows, chartId = "deptTrend") {
  const chart = getOrCreateChart(chartId);
  if (!chart) return;
  if (!Array.isArray(seriesRows) || seriesRows.length === 0) {
    chart.clear();
    chart.off("click");
    chart.setOption({
      title: {
        text: "暂无趋势数据",
        left: "center",
        top: "middle",
        textStyle: { color: "#94a3b8", fontSize: 14, fontWeight: 500 },
      },
      xAxis: { show: false, type: "category", data: [] },
      yAxis: { show: false, type: "value" },
      series: [],
    }, { notMerge: true });
    return;
  }

  const x = (seriesRows[0].points || []).map(i => i.label);
  const hasMultiple = seriesRows.length > 1;
  chart.setOption({
    color: ["#2563eb", "#16a34a", "#d97706", "#dc2626", "#0ea5e9", "#7c3aed", "#0891b2", "#65a30d"],
    tooltip: { trigger: "axis" },
    legend: hasMultiple ? { top: 8, textStyle: { color: "#334155" } } : { show: false },
    grid: { left: 44, right: 20, top: hasMultiple ? 50 : 24, bottom: 36 },
    xAxis: {
      type: "category",
      data: x,
      axisLine: { lineStyle: { color: "#94a3b8" } },
      axisLabel: { color: "#64748b" },
    },
    yAxis: {
      type: "value",
      axisLine: { show: false },
      splitLine: { lineStyle: { color: "#e2e8f0" } },
      axisLabel: { color: "#64748b" },
    },
    series: [{
      id: seriesRows[0].id,
      name: seriesRows[0].name,
      type: "line",
      smooth: true,
      symbol: "circle",
      symbolSize: hasMultiple ? 5 : 7,
      lineStyle: { width: hasMultiple ? 2 : 3 },
      areaStyle: hasMultiple ? undefined : {
        color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
          { offset: 0, color: "rgba(37,99,235,0.26)" },
          { offset: 1, color: "rgba(37,99,235,0.04)" },
        ]),
      },
      emphasis: { focus: "series" },
      data: (seriesRows[0].points || []).map(i => Number(i.value)),
    }, ...(seriesRows.slice(1).map(row => ({
      id: row.id,
      name: row.name,
      type: "line",
      smooth: true,
      symbol: "circle",
      symbolSize: 5,
      lineStyle: { width: 2 },
      emphasis: { focus: "series" },
      data: (row.points || []).map(i => Number(i.value)),
    })))],
  }, { notMerge: true });

  chart.off("click");
  chart.on("click", params => {
    if (!params || !params.seriesId) return;
    const userId = String(params.seriesId);
    const trendUserSelect = document.getElementById("trendUserSelect");
    if (!trendUserSelect || trendUserSelect.value === userId) return;
    trendUserSelect.value = userId;
    state.dashboard.selectedUserId = userId;
    loadDashboard();
  });
}

function renderEventPie(data, chartId = "eventPie") {
  const chart = getOrCreateChart(chartId);
  if (!chart) return;
  const seriesData = (data || []).map(i => ({ name: i.label, value: Number(i.value) }));
  chart.setOption({
    tooltip: { trigger: "item" },
    legend: { top: 8, textStyle: { color: "#334155" } },
    color: ["#2563eb", "#16a34a", "#d97706", "#dc2626", "#0ea5e9", "#7c3aed"],
    series: [{
      type: "pie",
      radius: ["44%", "70%"],
      center: ["50%", "58%"],
      label: { formatter: "{b}: {d}%" },
      labelLine: { length: 10, length2: 10 },
      itemStyle: { borderColor: "#fff", borderWidth: 2 },
      data: seriesData,
    }],
  });
}

function collectDashboardDepts() {
  return [...new Set(
    (state.users || [])
      .filter(u => u.role !== "ROOT_ADMIN")
      .map(u => (u.dept || "").trim())
      .filter(Boolean)
  )];
}

function getDashboardUsersByDept(dept) {
  return (state.users || [])
    .filter(u => u.role !== "ROOT_ADMIN")
    .filter(u => !dept || u.dept === dept);
}

function normalizeLeaderboardDeptSelection(preferred) {
  const depts = collectDashboardDepts();
  let deptA = state.dashboard.leaderboardDeptA || "";
  let deptB = state.dashboard.leaderboardDeptB || "";

  if (deptA && !depts.includes(deptA)) deptA = "";
  if (deptB && !depts.includes(deptB)) deptB = "";
  if (deptA && deptB && deptA === deptB) {
    if (preferred === "A") {
      deptB = "";
    } else {
      deptA = "";
    }
  }

  state.dashboard.leaderboardDeptA = deptA;
  state.dashboard.leaderboardDeptB = deptB;
}

function updateLeaderboardFilterOptions() {
  const wrap = document.getElementById("leaderboardFilterWrap");
  const selectA = document.getElementById("leaderboardDeptA");
  const selectB = document.getElementById("leaderboardDeptB");
  const allBtn = document.getElementById("leaderboardAllBtn");
  const tip = document.getElementById("leaderboardTip");
  if (!wrap || !selectA || !selectB || !allBtn) return;

  if (!isRootAdmin()) {
    wrap.style.display = "none";
    state.dashboard.leaderboardDeptA = "";
    state.dashboard.leaderboardDeptB = "";
    if (tip) {
      tip.textContent = "按当月量化分从高到低排序";
    }
    return;
  }

  normalizeLeaderboardDeptSelection("A");
  const depts = collectDashboardDepts();
  const options = [
    '<option value="">不选择</option>',
    ...depts.map(dept => `<option value="${dept}">${dept}</option>`),
  ].join("");

  selectA.innerHTML = options;
  selectB.innerHTML = options;
  selectA.value = state.dashboard.leaderboardDeptA;
  selectB.value = state.dashboard.leaderboardDeptB;
  wrap.style.display = "flex";

  const selected = [state.dashboard.leaderboardDeptA, state.dashboard.leaderboardDeptB].filter(Boolean);
  allBtn.disabled = selected.length === 0;
  if (tip) {
    tip.textContent = selected.length > 0
      ? `Ranked by monthly score (filter: ${selected.join(", ")})`
      : "Ranked by monthly score (scope: all departments)";
  }
}
function updateTrendFilterOptions() {
  const deptWrap = document.getElementById("trendDeptWrap");
  const deptSelect = document.getElementById("trendDeptSelect");
  const userSelect = document.getElementById("trendUserSelect");
  const trendTitle = document.getElementById("trendTitle");
  const trendResetBtn = document.getElementById("trendResetBtn");
  if (!deptWrap || !deptSelect || !userSelect || !trendTitle || !trendResetBtn) return;

  const depts = collectDashboardDepts();
  let selectedDept = state.dashboard.selectedDept;
  if (isRootAdmin()) {
    if (!selectedDept || !depts.includes(selectedDept)) {
      selectedDept = depts[0] || "";
    }
  } else {
    selectedDept = state.me && state.me.dept ? state.me.dept : (depts[0] || "");
  }
  state.dashboard.selectedDept = selectedDept;

  const deptOptions = depts.length > 0 ? depts : (selectedDept ? [selectedDept] : []);
  deptSelect.innerHTML = deptOptions.map(dept => `<option value="${dept}">${dept}</option>`).join("");
  deptSelect.value = selectedDept;
  deptSelect.disabled = !isRootAdmin();
  deptWrap.style.display = isRootAdmin() ? "inline-flex" : "none";

  const users = getDashboardUsersByDept(selectedDept);
  userSelect.innerHTML = [
    '<option value="">本科室全员趋势</option>',
    ...users.map(u => `<option value="${u.id}">${u.name}</option>`),
  ].join("");
  if (!users.some(u => String(u.id) === String(state.dashboard.selectedUserId))) {
    state.dashboard.selectedUserId = "";
  }
  userSelect.value = state.dashboard.selectedUserId;
  trendResetBtn.disabled = !state.dashboard.selectedUserId;

  const selectedUser = users.find(u => String(u.id) === String(state.dashboard.selectedUserId));
  if (selectedUser) {
    trendTitle.textContent = `${selectedUser.name} 作风趋势`;
  } else if (selectedDept) {
    trendTitle.textContent = `${selectedDept} 全员作风趋势`;
  } else {
    trendTitle.textContent = "科室全员作风趋势";
  }
}

async function buildTrendSeries() {
  const selectedDept = state.dashboard.selectedDept;
  const selectedUserId = state.dashboard.selectedUserId;
  const users = getDashboardUsersByDept(selectedDept);

  if (selectedUserId && users.length > 0) {
    const user = users.find(u => String(u.id) === String(selectedUserId));
    if (!user) {
      return [];
    }
    try {
      const points = await api(`/api/analytics/personal-trend?userId=${encodeURIComponent(user.id)}`);
      return [{
        id: String(user.id),
        name: user.name,
        points,
      }];
    } catch (e) {
      return [];
    }
  }

  if (users.length > 0) {
    const settled = await Promise.allSettled(
      users.map(u => api(`/api/analytics/personal-trend?userId=${encodeURIComponent(u.id)}`))
    );
    const rows = users
      .map((u, idx) => ({ user: u, result: settled[idx] }))
      .filter(x => x.result.status === "fulfilled")
      .map(x => ({
        id: String(x.user.id),
        name: x.user.name,
        points: x.result.value,
      }));
    if (rows.length > 0) {
      return rows;
    }
  }

  const deptQuery = selectedDept ? `?dept=${encodeURIComponent(selectedDept)}` : "";
  const deptPoints = await api(`/api/analytics/department-trend${deptQuery}`);
  return [{
    id: selectedDept ? `dept:${selectedDept}` : "dept:all",
    name: selectedDept || "全员",
    points: deptPoints,
  }];
}

function renderLeaderboards() {
  const panel = document.getElementById("leaderboardPanel");
  const grid = document.getElementById("leaderboardGrid");
  if (!panel || !grid) return;

  if (!canViewLeaderboard()) {
    panel.style.display = "none";
    grid.innerHTML = "";
    return;
  }

  panel.style.display = "block";
  const groups = Array.isArray(state.leaderboards) ? state.leaderboards : [];
  if (groups.length === 0) {
    grid.innerHTML = '<div class="leaderboard-card"><div class="muted-tip">暂无排行榜数据</div></div>';
    return;
  }

  grid.innerHTML = groups.map(group => {
    const rows = Array.isArray(group.rows) ? group.rows : [];
    const body = rows.length > 0
      ? rows.map(row => `
          <div class="leaderboard-row">
            <span class="leaderboard-rank">${row.rank}</span>
            <div>
              <div class="leaderboard-name">${row.name || "-"}</div>
              <div class="leaderboard-meta">${row.roleLabel || roleCodeLabel(row.role)}${row.dept ? ` · ${row.dept}` : ""}</div>
            </div>
            <div class="leaderboard-score">${formatMonthScore(row.monthScore)}</div>
          </div>
        `).join("")
      : '<div class="muted-tip">暂无人员数据</div>';

    return `
      <div class="leaderboard-card">
        <h4>${group.dept || "未分组"}</h4>
        <div class="leaderboard-list">${body}</div>
      </div>
    `;
  }).join("");
}

async function loadLeaderboards() {
  if (!canViewLeaderboard()) {
    state.leaderboards = [];
    renderLeaderboards();
    return;
  }
  let query = "";
  if (isRootAdmin()) {
    const params = new URLSearchParams();
    [state.dashboard.leaderboardDeptA, state.dashboard.leaderboardDeptB]
      .filter(Boolean)
      .forEach(dept => params.append("dept", dept));
    const encoded = params.toString();
    query = encoded ? `?${encoded}` : "";
  }
  state.leaderboards = await api(`/api/dashboard/leaderboard${query}`);
  renderLeaderboards();
}

async function afterLogin() {
  setLoginVisible(false);
  document.getElementById("userName").textContent = `${state.me.name}（${roleCodeLabel(state.me.role)}）`;
  setActiveSection("dashboard");
  initCharts();
  await loadUsers();
  fillOwnerOptions();
  applyUserFormPolicy();
  applyEventFormPermission();
  resetEventForm();
  await Promise.all([loadDashboard(), loadEvents(), loadWarnings(), loadQuery(), loadSystem()]);
}

async function loadDashboard() {
  try {
    const summary = await api("/api/dashboard/summary");
    const cards = [
      ["事件总数", summary.eventCount],
      ["预警总数", summary.warningCount],
      ["待处理预警", summary.pendingWarningCount],
      ["待处理反馈", summary.pendingFeedbackCount],
    ];
    document.getElementById("summaryCards").innerHTML = cards
      .map(c => `<div class="card"><div class="label">${c[0]}</div><div class="value">${c[1]}</div></div>`)
      .join("");
    const dashboardCards = [
      { label: "事件总数", value: summary.eventCount, target: "data" },
      { label: "告警总数", value: summary.warningCount, target: "warnings" },
      { label: "待处理告警", value: summary.pendingWarningCount, target: "warnings" },
      { label: "待处理反馈", value: summary.pendingFeedbackCount, target: "" },
    ];
    document.getElementById("summaryCards").innerHTML = dashboardCards
      .map(c => `<button type="button" class="card summary-card${c.target ? " is-clickable" : ""}" ${c.target ? `data-target="${c.target}"` : "disabled"}>
        <div class="label">${c.label}</div>
        <div class="value">${c.value}</div>
      </button>`)
      .join("");
    document.querySelectorAll(".summary-card[data-target]").forEach(card => {
      card.addEventListener("click", () => openSection(card.dataset.target));
    });

    disposeUnusedCharts(["deptTrend", "eventPie"]);
    updateTrendFilterOptions();
    updateLeaderboardFilterOptions();

    const dept = state.dashboard.selectedDept;
    const pieQuery = dept ? `?dept=${encodeURIComponent(dept)}` : "";
    const [trendSeries, pie] = await Promise.all([
      buildTrendSeries(),
      api(`/api/analytics/event-distribution${pieQuery}`),
    ]);
    renderTrend(trendSeries, "deptTrend");
    renderEventPie(pie, "eventPie");
    await loadLeaderboards();
    resizeCharts();
  } catch (e) {
    showToast(e.message, true);
  }
}

async function loadUsers() {
  try {
    state.users = await api("/api/users");
  } catch (e) {
    state.users = [];
  }
}

async function loadCategories() {
  state.categories = [];
}

function fillOwnerOptions() {
  const select = document.getElementById("eventOwner");
  select.innerHTML = state.users.map(u => `<option value="${u.id}">${u.name}（${u.dept}）</option>`).join("");
}

function fillCategoryOptions() {
  const select = document.getElementById("eventCategory");
  if (!select) return;
  select.innerHTML = state.categories.map(c => `<option value="${c.id}">${c.name}</option>`).join("");
}

function getCategoryIdByName(name) {
  if (!name) return null;
  const item = state.categories.find(c => c.name === name);
  return item ? Number(item.id) : null;
}

function applyEventFormPermission() {
  const disabled = !canManageEvents();
  ["eventOwner", "eventType", "eventScore", "eventDate", "eventDesc", "eventSubmitBtn", "importEventBtn"].forEach(id => {
    const el = document.getElementById(id);
    if (el) el.disabled = disabled;
  });
  const tipId = "eventFormPermissionTip";
  const oldTip = document.getElementById(tipId);
  if (oldTip) oldTip.remove();
  if (disabled) {
    const tip = document.createElement("div");
    tip.id = tipId;
    tip.style.gridColumn = "1 / -1";
    tip.style.color = "#b45309";
    tip.textContent = "当前角色无事件新增/编辑权限，仅可查看。";
    document.getElementById("eventForm").appendChild(tip);
  }
}

function resetEventForm() {
  state.editingEventId = null;
  const form = document.getElementById("eventForm");
  form.reset();
  document.getElementById("eventDate").value = new Date().toISOString().slice(0, 10);
  document.getElementById("eventSubmitBtn").textContent = "保存事件";
  document.getElementById("cancelEventEditBtn").style.display = "none";
}

function startEditEvent(id) {
  const item = state.events.find(e => Number(e.id) === Number(id));
  if (!item) {
    showToast("未找到该事件", true);
    return;
  }
  state.editingEventId = Number(item.id);
  document.getElementById("eventOwner").value = String(item.ownerUserId ?? "");
  document.getElementById("eventType").value = item.eventType || "正面事件";
  document.getElementById("eventScore").value = item.scoreDelta ?? "";
  document.getElementById("eventDate").value = item.occurredAt || new Date().toISOString().slice(0, 10);
  document.getElementById("eventDesc").value = item.description || "";
  document.getElementById("eventSubmitBtn").textContent = "保存修改";
  document.getElementById("cancelEventEditBtn").style.display = "inline-flex";
  document.getElementById("data").scrollIntoView({ behavior: "smooth", block: "start" });
}

window.editEvent = function editEvent(id) {
  if (!canManageEvents()) return;
  startEditEvent(id);
};

window.deleteEvent = async function deleteEvent(id) {
  if (!canManageEvents()) return;
  if (!window.confirm("确定要删除这条事件吗？")) return;
  try {
    await api(`/api/events/${id}`, { method: "DELETE" });
    showToast("事件删除成功");
    if (state.editingEventId === Number(id)) resetEventForm();
    await Promise.all([loadEvents(), loadDashboard(), loadWarnings(), loadQuery()]);
  } catch (e) {
    showToast(e.message, true);
  }
};

function renderEventRows(rows, targetId = "eventTable") {
  const body = document.getElementById(targetId);
  body.innerHTML = rows.map(r => {
    const actions = canManageEvents()
      ? `<button type="button" onclick="editEvent(${r.id})">编辑</button>
         <button type="button" onclick="deleteEvent(${r.id})">删除</button>`
      : "-";
    return `<tr>
      <td>${r.id}</td>
      <td>${r.occurredAt || ""}</td>
      <td>${r.ownerName || ""}</td>
      <td>${r.dept || ""}</td>
      <td>${r.eventType || ""}</td>
      <td>${r.scoreDelta ?? ""}</td>
      <td>${r.description || ""}</td>
      <td>${actions}</td>
    </tr>`;
  }).join("");
}

function renderQueryRows(rows) {
  document.getElementById("queryTable").innerHTML = rows.map(r => `
    <tr>
      <td>${r.occurredAt || ""}</td>
      <td>${r.ownerName || ""}</td>
      <td>${r.eventType || ""}</td>
      <td>${r.scoreDelta ?? ""}</td>
      <td>${r.description || ""}</td>
    </tr>
  `).join("");
}

async function loadEvents() {
  try {
    state.events = await api("/api/events");
    renderEventRows(state.events, "eventTable");
  } catch (e) {
    state.events = [];
    showToast(e.message, true);
  }
}

async function loadQuery() {
  try {
    const rows = await api("/api/events");
    renderQueryRows(rows);
  } catch (e) {
    showToast(e.message, true);
  }
}

async function submitEvent(e) {
  e.preventDefault();
  if (!canManageEvents()) {
    showToast("当前角色无操作权限", true);
    return;
  }

  const ownerUserId = Number(document.getElementById("eventOwner").value);
  const scoreDelta = Number(document.getElementById("eventScore").value);
  const occurredAt = document.getElementById("eventDate").value;
  const description = (document.getElementById("eventDesc").value || "").trim();

  if (!Number.isFinite(ownerUserId) || ownerUserId <= 0) {
    showToast("请选择责任人", true);
    return;
  }
  if (!Number.isFinite(scoreDelta)) {
    showToast("请填写量化值", true);
    return;
  }
  if (scoreDelta === 0) {
    showToast("量化值不能为0", true);
    return;
  }
  if (!occurredAt) {
    showToast("请选择日期", true);
    return;
  }
  if (!description) {
    showToast("请填写描述", true);
    return;
  }

  const payload = {
    ownerUserId,
    eventType: document.getElementById("eventType").value,
    scoreDelta,
    occurredAt,
    description,
  };

  const isEdit = state.editingEventId !== null;
  const url = isEdit ? `/api/events/${state.editingEventId}` : "/api/events";
  const method = isEdit ? "PUT" : "POST";

  try {
    await api(url, { method, body: payload });
    showToast(isEdit ? "事件修改成功" : "事件保存成功");
    resetEventForm();
    await Promise.all([loadEvents(), loadDashboard(), loadWarnings(), loadQuery()]);
  } catch (e2) {
    showToast(e2.message, true);
  }
}

async function importEvents() {
  const fileInput = document.getElementById("eventImportFile");
  if (!fileInput.files[0]) {
    showToast("请选择要上传的文件", true);
    return;
  }
  const form = new FormData();
  form.append("file", fileInput.files[0]);
  try {
    const res = await api("/api/events/import", { method: "POST", body: form });
    showToast(`导入完成 成功${res.success} 失败${res.failed}`);
    await Promise.all([loadEvents(), loadDashboard(), loadWarnings(), loadQuery()]);
  } catch (e) {
    showToast(e.message, true);
  }
}

async function submitFeedback(e) {
  e.preventDefault();
  try {
    await api("/api/feedback/public", {
      method: "POST",
      body: {
        anonymous: document.getElementById("feedbackAnonymous").value === "true",
        reporterName: document.getElementById("feedbackName").value,
        reporterContact: document.getElementById("feedbackContact").value,
        branch: document.getElementById("feedbackBranch").value,
        content: document.getElementById("feedbackContent").value,
      },
    });
    showToast("反馈提交成功");
    document.getElementById("feedbackForm").reset();
  } catch (e2) {
    showToast(e2.message, true);
  }
}

function warningTag(level) {
  if (level === "commend") return "green";
  if (level === "key-focus") return "red";
  if (level === "focus") return "orange";
  return "blue";
}

function warningLevelLabel(level) {
  if (level === "commend") return "表彰对象";
  if (level === "focus") return "关注对象";
  if (level === "key-focus") return "重点关注对象";
  if (level === "branch-alert") return "科室预警";
  return level || "-";
}

function warningStatusLabel(status) {
  if (status === "pending") return "待处理";
  if (status === "processing") return "处理中";
  if (status === "resolved") return "已处理";
  if (status === "reviewed") return "已复核";
  return status || "待处理";
}

async function loadWarnings() {
  try {
    const list = await api("/api/warnings");
    const canOperate = canUpdateWarningStatus();
    document.getElementById("warningTable").innerHTML = list.map(w => {
      const control = canOperate ? `
        <select id="st-${w.key}">
          <option value="pending">待处理</option>
          <option value="processing">处理中</option>
          <option value="resolved">已处理</option>
          <option value="reviewed">已复核</option>
        </select>
        <button type="button" onclick="updateWarningStatus('${w.key}')">保存</button>
      ` : "-";
      return `<tr>
        <td><span class="tag ${warningTag(w.level)}">${warningLevelLabel(w.level)}</span></td>
        <td>${w.targetName || "-"}</td>
        <td>${w.dept || w.branch || "-"}</td>
        <td>${w.reason || ""}</td>
        <td>${warningStatusLabel(w.status)}</td>
        <td>${control}</td>
      </tr>`;
    }).join("");

    if (canOperate) {
      list.forEach(w => {
        const el = document.getElementById(`st-${w.key}`);
        if (el) el.value = w.status || "pending";
      });
    }
  } catch (e) {
    showToast(e.message, true);
  }
}

window.updateWarningStatus = async function updateWarningStatus(key) {
  if (!canUpdateWarningStatus()) return;
  try {
    const status = document.getElementById(`st-${key}`).value;
    await api("/api/warnings/status", { method: "PUT", body: { key, status } });
    showToast("预警状态更新成功");
    await Promise.all([loadWarnings(), loadDashboard()]);
  } catch (e) {
    showToast(e.message, true);
  }
};

function warningTag(level) {
  if (level === "commend") return "green";
  if (level === "alert") return "red";
  if (level === "warning") return "orange";
  return "blue";
}

function warningLevelLabel(level) {
  if (level === "alert") return "告警";
  if (level === "warning") return "预警";
  if (level === "commend") return "表彰";
  return level || "-";
}

function warningStatusLabel(status) {
  if (status === "pending") return "待处理";
  if (status === "processing") return "处理中";
  if (status === "resolved") return "已处理";
  if (status === "reviewed") return "已复核";
  return status || "待处理";
}

function warningThresholdText(config) {
  if (!config) return "";
  return `当前阈值：告警 <= ${formatMonthScore(config.alertThreshold)}，预警 <= ${formatMonthScore(config.warningThreshold)}，表彰 >= ${formatMonthScore(config.commendThreshold)}`;
}

function renderWarningConfig() {
  const form = document.getElementById("warningConfigForm");
  const text = document.getElementById("warningThresholdText");
  if (!form || !text) return;

  text.textContent = warningThresholdText(state.warningConfig);
  form.style.display = isRootAdmin() ? "flex" : "none";

  if (!state.warningConfig) return;
  document.getElementById("alertThreshold").value = state.warningConfig.alertThreshold ?? "";
  document.getElementById("warningThreshold").value = state.warningConfig.warningThreshold ?? "";
  document.getElementById("commendThreshold").value = state.warningConfig.commendThreshold ?? "";
}

function notifyWarningPrompt(list) {
  const activeList = (list || []).filter(item => item.status !== "resolved" && item.status !== "reviewed");
  if (activeList.length === 0) {
    state.warningPromptDigest = "";
    return;
  }

  const digest = activeList.map(item => `${item.key}:${item.status}`).sort().join("|");
  if (digest === state.warningPromptDigest) return;
  state.warningPromptDigest = digest;

  const counter = { alert: 0, warning: 0, commend: 0 };
  activeList.forEach(item => {
    if (counter[item.level] !== undefined) counter[item.level] += 1;
  });

  const segments = [];
  if (counter.alert > 0) segments.push(`告警 ${counter.alert} 条`);
  if (counter.warning > 0) segments.push(`预警 ${counter.warning} 条`);
  if (counter.commend > 0) segments.push(`表彰 ${counter.commend} 条`);
  if (segments.length > 0) {
    showToast(`当前触发${segments.join("，")}`);
  }
}

async function loadWarnings() {
  try {
    const [list, config] = await Promise.all([
      api("/api/warnings"),
      api("/api/warnings/config"),
    ]);
    state.warningConfig = config;
    renderWarningConfig();

    const canOperate = canUpdateWarningStatus();
    document.getElementById("warningTable").innerHTML = list.map(w => {
      const control = canOperate ? `
        <select id="st-${w.key}">
          <option value="pending">待处理</option>
          <option value="processing">处理中</option>
          <option value="resolved">已处理</option>
          <option value="reviewed">已复核</option>
        </select>
        <button type="button" onclick="updateWarningStatus('${w.key}')">保存</button>
      ` : "-";
      return `<tr>
        <td><span class="tag ${warningTag(w.level)}">${warningLevelLabel(w.level)}</span></td>
        <td>${w.targetName || "-"}</td>
        <td>${w.dept || w.branch || "-"}</td>
        <td>${w.reason || ""}</td>
        <td>${warningStatusLabel(w.status)}</td>
        <td>${control}</td>
      </tr>`;
    }).join("");

    if (canOperate) {
      list.forEach(w => {
        const el = document.getElementById(`st-${w.key}`);
        if (el) el.value = w.status || "pending";
      });
    }
    notifyWarningPrompt(list);
  } catch (e) {
    showToast(e.message, true);
  }
}

async function saveWarningConfig(e) {
  e.preventDefault();
  if (!isRootAdmin()) return;

  try {
    const config = await api("/api/warnings/config", {
      method: "PUT",
      body: {
        alertThreshold: Number(document.getElementById("alertThreshold").value),
        warningThreshold: Number(document.getElementById("warningThreshold").value),
        commendThreshold: Number(document.getElementById("commendThreshold").value),
      },
    });
    state.warningConfig = config;
    renderWarningConfig();
    showToast("告警阈值已更新");
    await Promise.all([loadWarnings(), loadDashboard()]);
  } catch (error) {
    showToast(error.message, true);
  }
}

async function doQuery() {
  try {
    const keyword = encodeURIComponent(document.getElementById("queryKeyword").value || "");
    const start = document.getElementById("queryStart").value;
    const end = document.getElementById("queryEnd").value;
    const url = `/api/events?keyword=${keyword}&start=${start}&end=${end}`;
    const list = await api(url);
    renderQueryRows(list);
  } catch (e) {
    showToast(e.message, true);
  }
}

function formatMonthScore(value) {
  const n = Number(value);
  if (!Number.isFinite(n)) return "-";
  return Number.isInteger(n) ? String(n) : n.toFixed(1);
}

function renderUsers() {
  document.getElementById("userTable").innerHTML = state.users.map(u => {
    const canDelete = canManageSystem() && state.me && Number(u.id) !== Number(state.me.id);
    const action = canDelete ? `<button type="button" onclick="deleteUser(${u.id})">删除</button>` : "-";
    const monthScore = formatMonthScore(u.monthScore);
    return `
      <tr>
        <td>${u.id}</td>
        <td>${u.username}</td>
        <td>${u.name}</td>
        <td>${u.roleLabel || roleCodeLabel(u.role)}</td>
        <td>${u.branch || ""}</td>
        <td>${u.dept || ""}</td>
        <td>${monthScore}</td>
        <td>${action}</td>
      </tr>
    `;
  }).join("");
}

window.deleteUser = async function deleteUser(id) {
  if (!canManageSystem()) return;
  if (!window.confirm("确定要删除该用户吗？")) return;
  try {
    await api(`/api/users/${id}`, { method: "DELETE" });
    showToast("用户删除成功");
    await loadUsers();
    renderUsers();
    fillOwnerOptions();
  } catch (e) {
    showToast(e.message, true);
  }
};

async function resetMonthScores() {
  if (!isRootAdmin()) return;
  if (!window.confirm("该操作将把所有人员当月量化分初始化为100分，是否继续？")) return;
  if (!window.confirm("请再次确认：确定执行初始化吗？")) return;
  try {
    const result = await api("/api/users/reset-month-score", { method: "POST" });
    const count = Number(result && result.resetUsers);
    showToast(`初始化完成，已重置${Number.isFinite(count) ? count : 0}人`);
    await loadUsers();
    renderUsers();
    fillOwnerOptions();
    await Promise.all([loadDashboard(), loadWarnings(), loadQuery()]);
  } catch (e) {
    showToast(e.message, true);
  }
}

async function resetMonthScores() {
  if (!isRootAdmin()) return;
  if (!window.confirm("该操作会强制把所有人员当月分值置为100分，是否继续？")) return;
  if (!window.confirm("请再次确认：确定执行当月分值重置吗？")) return;
  try {
    const result = await api("/api/users/reset-month-score", { method: "POST" });
    const count = Number(result && result.resetUsers);
    showToast(`重置完成，已处理 ${Number.isFinite(count) ? count : 0} 人`);
    await loadUsers();
    renderUsers();
    fillOwnerOptions();
    await Promise.all([loadDashboard(), loadWarnings(), loadQuery()]);
  } catch (e) {
    showToast(e.message, true);
  }
}

function renderCategories() {
  document.getElementById("categoryTable").innerHTML = state.categories.map(c => `
    <tr>
      <td>${c.id}</td>
      <td>${c.name}</td>
      <td>${c.parentId}</td>
      <td>${c.enabled ? "启用" : "停用"}</td>
    </tr>
  `).join("");
}

function applyUserFormPolicy() {
  const roleSelect = document.getElementById("newRole");
  const branchInput = document.getElementById("newBranch");
  const deptInput = document.getElementById("newDept");
  if (!state.me) return;

  if (isDeptAdmin()) {
    roleSelect.innerHTML = `
      <option value="STAFF">普通员工</option>
      <option value="DEPT_LEADER">科室领导</option>
    `;
    branchInput.value = state.me.branch || "";
    deptInput.value = state.me.dept || "";
    branchInput.disabled = true;
    deptInput.disabled = true;
  } else {
    roleSelect.innerHTML = `
      <option value="STAFF">普通员工</option>
      <option value="DEPT_LEADER">科室领导</option>
      <option value="BRANCH_ADMIN">科室管理员</option>
      <option value="ROOT_ADMIN">党总支管理员</option>
    `;
    branchInput.disabled = false;
    deptInput.disabled = false;
  }
}

async function submitUser(e) {
  e.preventDefault();
  try {
    await api("/api/users", {
      method: "POST",
      body: {
        username: document.getElementById("newUsername").value.trim(),
        password: document.getElementById("newPassword").value,
        name: document.getElementById("newName").value.trim(),
        role: document.getElementById("newRole").value,
        branch: document.getElementById("newBranch").value.trim(),
        dept: document.getElementById("newDept").value.trim(),
      },
    });
    showToast("用户添加成功");
    document.getElementById("userForm").reset();
    applyUserFormPolicy();
    await loadUsers();
    renderUsers();
    fillOwnerOptions();
  } catch (e2) {
    showToast(e2.message, true);
  }
}

async function importUsers() {
  const fileInput = document.getElementById("userImportFile");
  if (!fileInput.files[0]) {
    showToast("请选择要上传的文件", true);
    return;
  }
  const form = new FormData();
  form.append("file", fileInput.files[0]);
  try {
    const res = await api("/api/users/import", { method: "POST", body: form });
    showToast(`导入完成 成功${res.success} 失败${res.failed}`);
    await loadUsers();
    renderUsers();
    fillOwnerOptions();
  } catch (e) {
    showToast(e.message, true);
  }
}

async function submitCategory(e) {
  e.preventDefault();
  try {
    await api("/api/categories", {
      method: "POST",
      body: {
        name: document.getElementById("categoryName").value.trim(),
        parentId: Number(document.getElementById("categoryParent").value || 0),
        sort: 1,
        enabled: true,
      },
    });
    showToast("分类添加成功");
    document.getElementById("categoryForm").reset();
    await loadCategories();
    renderCategories();
    fillCategoryOptions();
  } catch (e2) {
    showToast(e2.message, true);
  }
}

async function loadSystem() {
  const noPermissionPanel = document.getElementById("systemNoPermission");
  const userPanel = document.getElementById("userPanel");
  const categoryPanel = document.getElementById("categoryPanel");
  const resetWrap = document.getElementById("resetMonthScoreWrap");
  if (!canManageSystem()) {
    if (noPermissionPanel) noPermissionPanel.style.display = "block";
    if (userPanel) userPanel.style.display = "none";
    if (resetWrap) resetWrap.style.display = "none";
    return;
  }
  if (noPermissionPanel) noPermissionPanel.style.display = "none";
  if (userPanel) userPanel.style.display = "block";
  if (categoryPanel) categoryPanel.style.display = "none";
  if (resetWrap) resetWrap.style.display = isRootAdmin() ? "flex" : "none";
  renderUsers();
}

function bindEvents() {
  document.getElementById("refreshCaptcha").addEventListener("click", loadCaptcha);
  document.getElementById("loginForm").addEventListener("submit", loginSubmit);

  document.querySelectorAll(".nav-btn").forEach(btn => {
    btn.addEventListener("click", () => openSection(btn.dataset.section));
  });

  document.getElementById("eventForm").addEventListener("submit", submitEvent);
  document.getElementById("cancelEventEditBtn").addEventListener("click", resetEventForm);
  document.getElementById("eventDate").value = new Date().toISOString().slice(0, 10);
  document.getElementById("importEventBtn").addEventListener("click", importEvents);
  document.getElementById("downloadEventTpl").addEventListener("click", () => window.open("/api/events/template"));

  document.getElementById("feedbackForm").addEventListener("submit", submitFeedback);
  document.getElementById("doQuery").addEventListener("click", doQuery);
  const warningConfigForm = document.getElementById("warningConfigForm");
  if (warningConfigForm) {
    warningConfigForm.addEventListener("submit", saveWarningConfig);
  }
  const trendDeptSelect = document.getElementById("trendDeptSelect");
  if (trendDeptSelect) {
    trendDeptSelect.addEventListener("change", async e => {
      state.dashboard.selectedDept = e.target.value;
      state.dashboard.selectedUserId = "";
      await loadDashboard();
    });
  }
  const trendUserSelect = document.getElementById("trendUserSelect");
  if (trendUserSelect) {
    trendUserSelect.addEventListener("change", async e => {
      state.dashboard.selectedUserId = e.target.value;
      await loadDashboard();
    });
  }
  const trendResetBtn = document.getElementById("trendResetBtn");
  if (trendResetBtn) {
    trendResetBtn.addEventListener("click", async () => {
      state.dashboard.selectedUserId = "";
      await loadDashboard();
    });
  }
  const leaderboardDeptA = document.getElementById("leaderboardDeptA");
  if (leaderboardDeptA) {
    leaderboardDeptA.addEventListener("change", async e => {
      state.dashboard.leaderboardDeptA = e.target.value;
      normalizeLeaderboardDeptSelection("A");
      updateLeaderboardFilterOptions();
      await loadLeaderboards();
    });
  }
  const leaderboardDeptB = document.getElementById("leaderboardDeptB");
  if (leaderboardDeptB) {
    leaderboardDeptB.addEventListener("change", async e => {
      state.dashboard.leaderboardDeptB = e.target.value;
      normalizeLeaderboardDeptSelection("B");
      updateLeaderboardFilterOptions();
      await loadLeaderboards();
    });
  }
  const leaderboardAllBtn = document.getElementById("leaderboardAllBtn");
  if (leaderboardAllBtn) {
    leaderboardAllBtn.addEventListener("click", async () => {
      state.dashboard.leaderboardDeptA = "";
      state.dashboard.leaderboardDeptB = "";
      updateLeaderboardFilterOptions();
      await loadLeaderboards();
    });
  }

  document.getElementById("userForm").addEventListener("submit", submitUser);
  document.getElementById("importUserBtn").addEventListener("click", importUsers);
  document.getElementById("downloadUserTpl").addEventListener("click", () => window.open("/api/users/template"));
  const resetMonthScoreBtn = document.getElementById("resetMonthScoreBtn");
  if (resetMonthScoreBtn) {
    resetMonthScoreBtn.addEventListener("click", resetMonthScores);
  }
  const categoryForm = document.getElementById("categoryForm");
  if (categoryForm) {
    categoryForm.addEventListener("submit", submitCategory);
  }

  window.addEventListener("resize", resizeCharts);
}

async function bootstrap() {
  bindEvents();
  await loadCaptcha();
  const me = await getMe();
  if (me) {
    state.me = me;
    await afterLogin();
  } else {
    setLoginVisible(true);
  }
}

bootstrap();
