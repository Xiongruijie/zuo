const state = {
  me: null,
  users: [],
  categories: [],
  eventRules: [],
  events: [],
  selectedStaffEventIds: new Set(),
  selectedManagerEventIds: new Set(),
  editingEventId: null,
  editingManagerEventId: null,
  editingEventRuleId: null,
  eventRuleModule: "STAFF",
  charts: {},
  leaderboards: [],
  warningConfig: null,
  warningPromptDigest: "",
  dashboard: {
    selectedDept: "",
    selectedUserId: "",
    leaderboardDeptA: "",
    leaderboardDeptB: "",
    distributionStart: "",
    distributionEnd: "",
    behaviorStart: "",
    behaviorEnd: "",
    behaviorDept: "",
  },
  manager: {
    selectedUserId: "",
    start: "",
    end: "",
    distributionStart: "",
    distributionEnd: "",
  },
  eventFilters: {
    staff: {
      ownerUserId: "",
      nature: "",
      start: "",
      end: "",
      keyword: "",
    },
    manager: {
      ownerUserId: "",
      nature: "",
      start: "",
      end: "",
      keyword: "",
    },
  },
  summary: {
    start: "",
    end: "",
    dept: "",
  },
  backdoor: {
    versionTapCount: 0,
    lastTapAt: 0,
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

async function apiRaw(url, options = {}) {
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
  return json;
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

function roleLabelDisplay(roleLabel, roleCode = "") {
  const value = String(roleLabel || roleCode || "").trim();
  const upper = value.toUpperCase();
  if (upper === "ROOT_ADMIN" || upper === "ROOT ADMIN") return "党总支管理员";
  if (upper === "BRANCH_ADMIN" || upper === "BRANCH ADMIN") return "科室管理员";
  if (upper === "DEPT_LEADER" || upper === "DEPT LEADER") return "科室领导";
  if (upper === "STAFF") return "普通员工";
  return value || "-";
}

function normalizeRoleCodeInput(roleInput) {
  const value = String(roleInput || "").trim();
  const upper = value.toUpperCase();
  if (upper === "ROOT_ADMIN" || upper === "ROOT ADMIN" || value === "党总支管理员") return "ROOT_ADMIN";
  if (upper === "BRANCH_ADMIN" || upper === "BRANCH ADMIN" || value === "科室管理员") return "BRANCH_ADMIN";
  if (upper === "DEPT_LEADER" || upper === "DEPT LEADER" || value === "科室领导") return "DEPT_LEADER";
  if (upper === "STAFF" || value === "普通员工" || value === "员工") return "STAFF";
  return upper;
}

function eventNatureLabel(nature) {
  return normalizeEventNature(nature) === "ALERT" ? "苗头问题" : "正面问题";
}

function normalizeDisplayLabel(label) {
  const raw = String(label || "").trim();
  if (!raw) return "-";
  return raw
    .replace(/\bPOSITIVE\b/gi, "正面问题")
    .replace(/\bALERT\b/gi, "苗头问题");
}

function buildRuleSceneIndicatorLabel(rule) {
  const scene = String(rule?.sceneText || "").trim();
  const indicator = String(rule?.indicatorText || "").trim();
  if (scene && indicator) return `${scene} / ${indicator}`;
  if (scene) return scene;
  if (indicator) return indicator;
  const major = String(rule?.majorCategory || "").trim();
  const minor = String(rule?.minorCategory || "").trim();
  if (major && minor) return `${major} / ${minor}`;
  return major || minor || "";
}

function getRuleStyleSummaryExamples(rule) {
  if (!rule) return [];
  const list = [
    rule.styleSummaryExample1,
    rule.styleSummaryExample2,
    rule.styleSummaryExample3,
    rule.styleSummaryExample4,
    rule.styleSummaryExample,
  ];
  const normalized = [];
  list.forEach(value => {
    const text = String(value || "").trim();
    if (text && !normalized.includes(text)) {
      normalized.push(text);
    }
  });
  return normalized;
}

function firstRuleStyleSummaryExample(rule) {
  const examples = getRuleStyleSummaryExamples(rule);
  return examples.length > 0 ? examples[0] : "";
}

function parseLegacyRuleCategoryLabel(label) {
  const raw = String(label || "").trim();
  const parts = raw.split("/").map(s => String(s || "").trim()).filter(Boolean);
  if (parts.length < 3) return null;
  const natureToken = parts[0].toUpperCase();
  if (natureToken !== "POSITIVE" && natureToken !== "ALERT") return null;
  return {
    nature: natureToken,
    major: parts[1],
    minor: parts[2],
  };
}

function resolveEventLabelDisplay(label) {
  const raw = String(label || "").trim();
  if (!raw) return "-";
  const legacy = parseLegacyRuleCategoryLabel(raw);
  if (legacy) {
    const matched = (state.eventRules || [])
      .filter(rule => normalizeEventNature(rule?.eventNature) === legacy.nature)
      .filter(rule => String(rule?.majorCategory || "").trim() === legacy.major)
      .filter(rule => String(rule?.minorCategory || "").trim() === legacy.minor)
      .sort((a, b) => {
        const deptA = String(a?.dept || "").trim();
        const deptB = String(b?.dept || "").trim();
        if (!!deptA !== !!deptB) return deptA ? -1 : 1;
        return Number(a?.id || 0) - Number(b?.id || 0);
      })[0];
    if (matched) {
      return buildRuleSceneIndicatorLabel(matched);
    }
  }
  return normalizeDisplayLabel(raw);
}

function formatCategoryDisplay(categoryName) {
  return resolveEventLabelDisplay(categoryName || "未分类");
}

function isRootAdmin() {
  return state.me && state.me.role === "ROOT_ADMIN";
}

function isDeptAdmin() {
  return state.me && state.me.role === "BRANCH_ADMIN";
}

function isDeptLeader() {
  return state.me && state.me.role === "DEPT_LEADER";
}

function canEditUsers() {
  return isRootAdmin() || isDeptAdmin() || isDeptLeader();
}

function canCreateUsers() {
  return isRootAdmin() || isDeptAdmin();
}

function canDeleteUsers() {
  return isRootAdmin() || isDeptAdmin();
}

function canEditTargetUser(user) {
  if (!state.me || !user || !canEditUsers()) return false;
  if (!isStaffUser(user)) return false;
  if (Number(user.id) === Number(state.me.id)) return false;
  return true;
}

function canManageSystem() {
  return canEditUsers();
}

function canManageEvents() {
  return isRootAdmin() || isDeptAdmin() || isDeptLeader();
}

function canManageCategories() {
  return isRootAdmin() || isDeptAdmin();
}

function canManageManagerCenter() {
  return isRootAdmin();
}

function canViewFunctionSummary() {
  return isRootAdmin() || isDeptAdmin() || isDeptLeader();
}

function canManageEventRules() {
  return isRootAdmin() || isDeptAdmin();
}

function isManagerRole(role) {
  return role === "BRANCH_ADMIN" || role === "DEPT_LEADER";
}

function isManagerUser(user) {
  if (!user) return false;
  if (typeof user.manager === "boolean") return user.manager;
  return isManagerRole(user.role);
}

function isStaffUser(user) {
  if (!user) return false;
  return String(user.role || "").toUpperCase() === "STAFF" && !isManagerUser(user);
}

function getManagedStaffUsers() {
  return (state.users || [])
    .filter(isStaffUser)
    .sort((a, b) => {
      const deptCmp = compareNaturalText((a.dept || "").toString(), (b.dept || "").toString());
      if (deptCmp !== 0) return deptCmp;
      return compareNaturalText((a.name || "").toString(), (b.name || "").toString());
    });
}

function canViewLeaderboard() {
  return isRootAdmin() || isDeptAdmin();
}

function canUpdateWarningStatus() {
  if (!state.me) return false;
  return state.me.role === "ROOT_ADMIN" || state.me.role === "BRANCH_ADMIN" || state.me.role === "DEPT_LEADER";
}

function redirectToPlatformLogin() {
  window.location.href = "/platform/login";
}

function goPlatform() {
  window.location.href = "/platform/console";
}

function setActiveSection(id) {
  document.querySelectorAll(".nav-btn").forEach(btn => btn.classList.toggle("active", btn.dataset.section === id));
  document.querySelectorAll(".page").forEach(page => page.classList.toggle("active", page.id === id));
}

async function openSection(id) {
  if ((id === "manager-dynamics" || id === "manager-events") && !canManageManagerCenter()) {
    id = "dashboard";
  }
  if (id === "event-rules" && !canManageEventRules()) {
    id = "dashboard";
  }
  if (id === "function-summary" && !canViewFunctionSummary()) {
    id = "dashboard";
  }
  setActiveSection(id);
  if (id === "dashboard") await loadDashboard();
  if (id === "data") {
    await Promise.all([loadEvents(), loadEventRules()]);
    fillCategoryOptions();
  }
  if (id === "manager-dynamics") await loadManagerDynamics();
  if (id === "manager-events") await loadManagerEventManagement();
  if (id === "event-rules") await loadEventRulePage();
  if (id === "warnings") await loadWarnings();
  if (id === "query") await loadQuery();
  if (id === "function-summary") await loadFunctionSummaryPage();
  resizeCharts();
}

function setAppVisible(visible) {
  const app = document.getElementById("appView");
  if (!app) return;
  app.classList.toggle("hidden", !visible);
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
    if (btn) {
      btn.dataset.loading = "0";
      btn.disabled = false;
    }
    redirectToPlatformLogin();
  }
}

window.logout = logout;
window.goPlatform = goPlatform;

function initCharts() {
  if (!window.echarts) {
    showToast("图表库加载失败", true);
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
  if (chartId !== "deptTrend") {
    return;
  }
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
  const seriesData = (data || []).map(i => ({
    name: resolveEventLabelDisplay(i.label),
    value: Number(i.value),
  }));
  if (seriesData.length === 0) {
    chart.clear();
    chart.setOption({
      title: {
        text: "暂无分布数据",
        left: "center",
        top: "middle",
        textStyle: { color: "#94a3b8", fontSize: 14, fontWeight: 500 },
      },
      series: [],
    }, { notMerge: true });
    return;
  }
  chart.setOption({
    tooltip: { trigger: "item" },
    legend: {
      type: "scroll",
      top: 6,
      left: "center",
      width: "92%",
      textStyle: { color: "#334155" },
    },
    color: ["#2563eb", "#16a34a", "#d97706", "#dc2626", "#0ea5e9", "#7c3aed"],
    series: [{
      type: "pie",
      radius: ["40%", "68%"],
      center: ["50%", "60%"],
      label: {
        formatter: params => `${params.name}: ${params.percent}%`,
        width: 220,
        overflow: "break",
        lineHeight: 16,
      },
      labelLine: { length: 10, length2: 10 },
      itemStyle: { borderColor: "#fff", borderWidth: 2 },
      data: seriesData,
    }],
  });
}

function renderEventHeatmap(payload, chartId = "managerCategoryHeatmap") {
  const chart = getOrCreateChart(chartId);
  if (!chart) return;
  const xLabels = Array.isArray(payload?.xLabels) ? payload.xLabels : [];
  const yLabels = Array.isArray(payload?.yLabels) ? payload.yLabels : [];
  const points = Array.isArray(payload?.data) ? payload.data : [];
  if (xLabels.length === 0 || yLabels.length === 0 || points.length === 0) {
    chart.clear();
    chart.setOption({
      title: {
        text: "暂无事件分布热力数据",
        left: "center",
        top: "middle",
        textStyle: { color: "#94a3b8", fontSize: 14, fontWeight: 500 },
      },
      xAxis: { show: false, type: "category", data: [] },
      yAxis: { show: false, type: "category", data: [] },
      series: [],
    }, { notMerge: true });
    return;
  }
  const maxValue = Math.max(...points.map(item => Number(item[2]) || 0), 1);
  chart.setOption({
    tooltip: {
      position: "top",
      formatter: params => {
        const value = Array.isArray(params?.value) ? Number(params.value[2]) || 0 : 0;
        return `${params?.name || ""}<br/>${params?.seriesName || "事件分布"}: ${value}`;
      },
    },
    grid: { left: 190, right: 20, top: 18, bottom: 62 },
    xAxis: {
      type: "category",
      data: xLabels,
      splitArea: { show: true },
      axisLine: { lineStyle: { color: "#94a3b8" } },
      axisLabel: { color: "#64748b", rotate: 35 },
    },
    yAxis: {
      type: "category",
      data: yLabels,
      splitArea: { show: true },
      axisLine: { lineStyle: { color: "#94a3b8" } },
      axisLabel: { color: "#334155", width: 170, overflow: "truncate" },
    },
    visualMap: {
      min: 1,
      max: maxValue,
      calculable: true,
      orient: "horizontal",
      left: "center",
      bottom: 8,
      inRange: {
        color: ["#e0f2fe", "#7dd3fc", "#38bdf8", "#0284c7", "#0c4a6e"],
      },
      textStyle: { color: "#475569" },
    },
    series: [{
      name: "事件次数",
      type: "heatmap",
      data: points,
      label: {
        show: true,
        formatter: params => {
          const value = Array.isArray(params?.value) ? Number(params.value[2]) || 0 : 0;
          return value > 0 ? String(value) : "";
        },
        color: "#0f172a",
        fontSize: 10,
      },
      emphasis: {
        itemStyle: {
          shadowBlur: 6,
          shadowColor: "rgba(15,23,42,0.35)",
        },
      },
    }],
  }, { notMerge: true });
}

function renderCategoryTrend(seriesRows, chartId = "managerCategoryTrendChart") {
  const chart = getOrCreateChart(chartId);
  if (!chart) return;
  if (!Array.isArray(seriesRows) || seriesRows.length === 0) {
    chart.clear();
    chart.setOption({
      title: {
        text: "暂无分类趋势数据",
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
  chart.setOption({
    color: ["#2563eb", "#16a34a", "#d97706", "#dc2626", "#0ea5e9", "#7c3aed", "#0891b2", "#65a30d"],
    tooltip: { trigger: "axis" },
    legend: { top: 8, textStyle: { color: "#334155" } },
    grid: { left: 46, right: 20, top: 54, bottom: 36 },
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
    series: seriesRows.map(row => ({
      id: row.id,
      name: resolveEventLabelDisplay(row.name),
      type: "line",
      smooth: true,
      stack: "categoryTotal",
      symbol: "circle",
      symbolSize: 4,
      lineStyle: { width: 2 },
      areaStyle: { opacity: 0.22 },
      emphasis: { focus: "series" },
      data: (row.points || []).map(i => Number(i.value) || 0),
    })),
  }, { notMerge: true });
}

function renderBehaviorDynamics(data, chartId = "behaviorDynamicsChart") {
  const chart = getOrCreateChart(chartId);
  if (!chart) return;
  const list = (data || []).slice(0, 12);
  if (list.length === 0) {
    chart.clear();
    chart.setOption({
      title: {
        text: "暂无行为动态数据",
        left: "center",
        top: "middle",
        textStyle: { color: "#94a3b8", fontSize: 14, fontWeight: 500 },
      },
      xAxis: { show: false, type: "value" },
      yAxis: { show: false, type: "category", data: [] },
      series: [],
    }, { notMerge: true });
    return;
  }
  const labels = list.map(item => item.label || "-");
  const displayLabels = labels.map(label => resolveEventLabelDisplay(label));
  const values = list.map(item => Number(item.value) || 0);
  chart.setOption({
    grid: { left: 190, right: 24, top: 20, bottom: 26 },
    tooltip: { trigger: "axis", axisPointer: { type: "shadow" } },
    xAxis: {
      type: "value",
      axisLine: { lineStyle: { color: "#94a3b8" } },
      splitLine: { lineStyle: { color: "#e2e8f0" } },
      axisLabel: { color: "#64748b" },
    },
    yAxis: {
      type: "category",
      data: displayLabels,
      axisLabel: { color: "#334155", width: 180, overflow: "truncate" },
      axisLine: { lineStyle: { color: "#94a3b8" } },
    },
    series: [{
      type: "bar",
      data: values,
      barWidth: 16,
      itemStyle: {
        color: new echarts.graphic.LinearGradient(1, 0, 0, 0, [
          { offset: 0, color: "#22c55e" },
          { offset: 1, color: "#2563eb" },
        ]),
        borderRadius: [6, 6, 6, 6],
      },
      label: { show: true, position: "right", color: "#334155" },
    }],
  }, { notMerge: true });
}

function collectDashboardDepts() {
  return [...new Set(
    (state.users || [])
      .filter(u => u.role !== "ROOT_ADMIN")
      .filter(u => !isManagerUser(u))
      .map(u => (u.dept || "").trim())
      .filter(Boolean)
  )].sort(compareNaturalText);
}

function getDashboardUsersByDept(dept) {
  return (state.users || [])
    .filter(u => u.role !== "ROOT_ADMIN")
    .filter(u => !isManagerUser(u))
    .filter(u => !dept || deptMatches(u.dept, dept))
    .sort((a, b) => compareNaturalText(a.name || "", b.name || ""));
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
      ? `按当月量化分排序（筛选：${selected.join("、")}）`
      : "按当月量化分排序（范围：全部科室）";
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
    const meDept = state.me && state.me.dept ? String(state.me.dept).trim() : "";
    if (meDept && depts.includes(meDept)) {
      selectedDept = meDept;
    } else {
      selectedDept = depts[0] || meDept || "";
    }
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
    trendTitle.textContent = `${selectedDept} 一线作风趋势`;
  } else {
    trendTitle.textContent = "一线全员作风趋势";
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
              <div class="leaderboard-meta">${roleLabelDisplay(row.roleLabel, row.role)}${row.dept ? ` · ${row.dept}` : ""}</div>
            </div>
            <div class="leaderboard-score">${formatMonthScore(row.monthScore)}</div>
          </div>
        `).join("")
      : '<div class="muted-tip">暂无人员数据</div>';

    return `
      <div class="leaderboard-card">
        <h4>${group.dept || "未分配科室"}</h4>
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

function applyNavigationPolicy() {
  const managerDynamicsNavBtn = document.getElementById("managerDynamicsNavBtn");
  const managerEventsNavBtn = document.getElementById("managerEventsNavBtn");
  const eventRuleNavBtn = document.getElementById("eventRuleNavBtn");
  const functionSummaryNavBtn = document.getElementById("functionSummaryNavBtn");
  if (managerDynamicsNavBtn) {
    managerDynamicsNavBtn.style.display = canManageManagerCenter() ? "block" : "none";
  }
  if (managerEventsNavBtn) {
    managerEventsNavBtn.style.display = canManageManagerCenter() ? "block" : "none";
  }
  if (eventRuleNavBtn) {
    eventRuleNavBtn.style.display = canManageEventRules() ? "block" : "none";
  }
  if (functionSummaryNavBtn) {
    functionSummaryNavBtn.style.display = canViewFunctionSummary() ? "block" : "none";
  }
}

async function afterLogin() {
  setAppVisible(true);
  document.getElementById("userName").textContent = state.me.name || "-";
  applyNavigationPolicy();
  setActiveSection("dashboard");
  initCharts();
  await loadUsers();
  await loadEventRules();
  fillOwnerOptions();
  fillManagerOwnerOptions();
  syncEventFilterInputs();
  fillCategoryOptions();
  applyUserFormPolicy();
  applyEventFormPermission();
  resetEventForm();
  await Promise.allSettled([loadDashboard(), loadEvents(), loadWarnings(), loadQuery()]);
}

async function loadDashboard() {
  try {
    const summary = await api("/api/dashboard/summary");
    const cards = [
      ["事件总数", summary.eventCount],
      ["告警总数", summary.warningCount],
      ["待处理告警", summary.pendingWarningCount],
    ];
    document.getElementById("summaryCards").innerHTML = cards
      .map(c => `<div class="card"><div class="label">${c[0]}</div><div class="value">${c[1]}</div></div>`)
      .join("");
    const dashboardCards = [
      { label: "事件总数", value: summary.eventCount, target: "data" },
      { label: "告警总数", value: summary.warningCount, target: "warnings" },
      { label: "待处理告警", value: summary.pendingWarningCount, target: "warnings" },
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

    disposeUnusedCharts(["deptTrend", "eventPiePositive", "eventPieAlert", "behaviorDynamicsPositiveChart", "behaviorDynamicsAlertChart"]);
    updateTrendFilterOptions();
    updateLeaderboardFilterOptions();
    updateDistributionFilterOptions();
    updateBehaviorFilterOptions();

    const dept = state.dashboard.selectedDept;
    const distributionParams = new URLSearchParams();
    if (dept) distributionParams.set("dept", dept);
    if (state.dashboard.distributionStart) distributionParams.set("start", state.dashboard.distributionStart);
    if (state.dashboard.distributionEnd) distributionParams.set("end", state.dashboard.distributionEnd);
    distributionParams.set("subject", "STAFF");
    distributionParams.set("groupBy", "STYLE_SUMMARY");
    const positivePieParams = new URLSearchParams(distributionParams.toString());
    positivePieParams.set("eventNature", "POSITIVE");
    const alertPieParams = new URLSearchParams(distributionParams.toString());
    alertPieParams.set("eventNature", "ALERT");
    const behaviorParams = new URLSearchParams();
    if (state.dashboard.behaviorStart) behaviorParams.set("start", state.dashboard.behaviorStart);
    if (state.dashboard.behaviorEnd) behaviorParams.set("end", state.dashboard.behaviorEnd);
    const behaviorDept = isRootAdmin()
      ? (state.dashboard.behaviorDept || "")
      : (state.dashboard.behaviorDept || state.dashboard.selectedDept || state.me?.dept || "");
    if (behaviorDept) behaviorParams.set("dept", behaviorDept);
    behaviorParams.set("subject", "STAFF");
    const behaviorPositiveParams = new URLSearchParams(behaviorParams.toString());
    behaviorPositiveParams.set("eventNature", "POSITIVE");
    const behaviorAlertParams = new URLSearchParams(behaviorParams.toString());
    behaviorAlertParams.set("eventNature", "ALERT");
    const [trendSeries, positivePieRaw, alertPieRaw, behaviorPositiveStats, behaviorAlertStats] = await Promise.all([
      buildTrendSeries(),
      api(`/api/analytics/event-distribution?${positivePieParams.toString()}`),
      api(`/api/analytics/event-distribution?${alertPieParams.toString()}`),
      api(`/api/analytics/behavior-dynamics?${behaviorPositiveParams.toString()}`),
      api(`/api/analytics/behavior-dynamics?${behaviorAlertParams.toString()}`),
    ]);
    let positivePie = Array.isArray(positivePieRaw) ? positivePieRaw : [];
    let alertPie = Array.isArray(alertPieRaw) ? alertPieRaw : [];
    if ((positivePie.length + alertPie.length) === 0) {
      const fallbackPositiveParams = new URLSearchParams(positivePieParams.toString());
      const fallbackAlertParams = new URLSearchParams(alertPieParams.toString());
      fallbackPositiveParams.delete("subject");
      fallbackAlertParams.delete("subject");
      const [fallbackPositive, fallbackAlert] = await Promise.all([
        api(`/api/analytics/event-distribution?${fallbackPositiveParams.toString()}`),
        api(`/api/analytics/event-distribution?${fallbackAlertParams.toString()}`),
      ]);
      if ((Array.isArray(fallbackPositive) && fallbackPositive.length > 0)
        || (Array.isArray(fallbackAlert) && fallbackAlert.length > 0)) {
        positivePie = Array.isArray(fallbackPositive) ? fallbackPositive : [];
        alertPie = Array.isArray(fallbackAlert) ? fallbackAlert : [];
      }
    }
    renderTrend(trendSeries, "deptTrend");
    renderEventPie(positivePie, "eventPiePositive");
    renderEventPie(alertPie, "eventPieAlert");
    renderBehaviorDynamics(behaviorPositiveStats, "behaviorDynamicsPositiveChart");
    renderBehaviorDynamics(behaviorAlertStats, "behaviorDynamicsAlertChart");
    await loadLeaderboards();
    resizeCharts();
  } catch (e) {
    showToast(e.message, true);
  }
}

function getManagerUsers() {
  return (state.users || [])
    .filter(u => isManagerUser(u))
    .sort((a, b) => compareNaturalText(a.name || "", b.name || ""));
}

function updateManagerFilterOptions() {
  const userSelect = document.getElementById("managerUserSelect");
  const startEl = document.getElementById("managerStart");
  const endEl = document.getElementById("managerEnd");
  const behaviorStartEl = document.getElementById("managerBehaviorStart");
  const behaviorEndEl = document.getElementById("managerBehaviorEnd");
  const distributionStartEl = document.getElementById("managerDistributionStart");
  const distributionEndEl = document.getElementById("managerDistributionEnd");
  const title = document.getElementById("managerTrendTitle");
  const resetBtn = document.getElementById("managerResetBtn");
  if (!userSelect || !startEl || !endEl || !title || !resetBtn) return;

  const users = getManagerUsers();
  userSelect.innerHTML = [
    '<option value="">全部管理者</option>',
    ...users.map(u => `<option value="${u.id}">${u.name}</option>`),
  ].join("");
  if (!users.some(u => String(u.id) === String(state.manager.selectedUserId))) {
    state.manager.selectedUserId = "";
  }
  userSelect.value = state.manager.selectedUserId || "";

  const today = new Date().toISOString().slice(0, 10);
  if (!state.manager.end) state.manager.end = today;
  if (!state.manager.start) {
    const start = new Date();
    start.setDate(start.getDate() - 30);
    state.manager.start = start.toISOString().slice(0, 10);
  }
  startEl.value = state.manager.start;
  endEl.value = state.manager.end;
  if (behaviorStartEl) behaviorStartEl.value = state.manager.start;
  if (behaviorEndEl) behaviorEndEl.value = state.manager.end;
  if (!state.manager.distributionStart) state.manager.distributionStart = state.manager.start;
  if (!state.manager.distributionEnd) state.manager.distributionEnd = state.manager.end;
  if (distributionStartEl) distributionStartEl.value = state.manager.distributionStart;
  if (distributionEndEl) distributionEndEl.value = state.manager.distributionEnd;

  const selectedUser = users.find(u => String(u.id) === String(state.manager.selectedUserId));
  if (selectedUser) {
    title.textContent = `${selectedUser.name} 作风趋势`;
  } else {
    title.textContent = "管理者作风趋势";
  }
  resetBtn.disabled = !state.manager.selectedUserId;
}

async function buildManagerTrendSeries() {
  const selectedUserId = state.manager.selectedUserId;
  const users = getManagerUsers();
  const params = new URLSearchParams();
  if (state.manager.start) params.set("start", state.manager.start);
  if (state.manager.end) params.set("end", state.manager.end);
  const baseQuery = params.toString();

  const fetchForUser = async user => {
    const query = new URLSearchParams(baseQuery);
    query.set("userId", user.id);
    const points = await api(`/api/analytics/personal-trend?${query.toString()}`);
    return {
      id: String(user.id),
      name: user.name,
      points,
    };
  };

  if (selectedUserId) {
    const user = users.find(u => String(u.id) === String(selectedUserId));
    if (!user) return [];
    try {
      return [await fetchForUser(user)];
    } catch (e) {
      return [];
    }
  }

  if (users.length === 0) {
    return [];
  }
  const settled = await Promise.allSettled(users.map(fetchForUser));
  return users
    .map((u, idx) => ({ user: u, result: settled[idx] }))
    .filter(x => x.result.status === "fulfilled")
    .map(x => x.result.value);
}

function buildManagerAnalyticsParams() {
  const params = new URLSearchParams();
  params.set("subject", "MANAGER");
  if (state.manager.start) params.set("start", state.manager.start);
  if (state.manager.end) params.set("end", state.manager.end);
  if (state.manager.selectedUserId) params.set("userId", state.manager.selectedUserId);
  return params;
}

function buildManagerDistributionParams(eventNature) {
  const params = new URLSearchParams();
  params.set("subject", "MANAGER");
  if (state.manager.selectedUserId) params.set("userId", state.manager.selectedUserId);
  if (state.manager.distributionStart) params.set("start", state.manager.distributionStart);
  if (state.manager.distributionEnd) params.set("end", state.manager.distributionEnd);
  params.set("groupBy", "STYLE_SUMMARY");
  params.set("eventNature", eventNature);
  return params;
}

function renderManagerLeaderboard() {
  const body = document.getElementById("managerLeaderboardTable");
  if (!body) return;

  const rows = getManagerUsers()
    .filter(u => !state.manager.selectedUserId || String(u.id) === String(state.manager.selectedUserId))
    .sort((a, b) => {
      const scoreDiff = Number(b.monthScore || 0) - Number(a.monthScore || 0);
      if (Math.abs(scoreDiff) > 0.00001) return scoreDiff;
      return compareNaturalText(a.name || "", b.name || "");
    });

  if (rows.length === 0) {
    body.innerHTML = '<tr><td colspan="5">暂无管理者数据</td></tr>';
    return;
  }

  body.innerHTML = rows.map((u, idx) => `
    <tr>
      <td>${idx + 1}</td>
      <td>${u.name || "-"}</td>
      <td>${roleLabelDisplay(u.roleLabel, u.role)}</td>
      <td>${u.dept || "-"}</td>
      <td>${formatMonthScore(u.monthScore)}</td>
    </tr>
  `).join("");
}

function getManagerDynamicsRows() {
  const start = String(state.manager.start || "").trim();
  const end = String(state.manager.end || "").trim();
  return getManagerEventRows().filter(row => {
    if (state.manager.selectedUserId && String(row.ownerUserId) !== String(state.manager.selectedUserId)) {
      return false;
    }
    const day = String(row.occurredAt || "");
    if (start && day < start) return false;
    if (end && day > end) return false;
    return true;
  });
}

function renderManagerSummaryCards(rows) {
  const cards = document.getElementById("managerSummaryCards");
  if (!cards) return;
  const total = rows.length;
  const positiveCount = rows.filter(item => getEventNatureByRow(item) === "POSITIVE").length;
  const alertCount = rows.filter(item => getEventNatureByRow(item) === "ALERT").length;
  const totalScore = rows.reduce((sum, item) => sum + (Number(item.scoreDelta) || 0), 0);
  cards.innerHTML = [
    { label: "事件总数", value: total },
    { label: "正面问题", value: positiveCount },
    { label: "苗头问题", value: alertCount },
    { label: "量化值合计", value: formatMonthScore(totalScore) },
  ].map(item => `<div class="card"><div class="label">${item.label}</div><div class="value">${item.value}</div></div>`).join("");
}

function fillManagerOwnerOptions() {
  const select = document.getElementById("managerEventOwner");
  const users = getManagerUsers();
  if (select) {
    select.innerHTML = users.map(u => `<option value="${u.id}">${u.name}(${u.dept || "-"})</option>`).join("");
  }
  const filterOwner = document.getElementById("managerEventFilterOwner");
  if (filterOwner) {
    filterOwner.innerHTML = [
      '<option value="">全部责任人</option>',
      ...users.map(u => `<option value="${u.id}">${u.name}(${u.dept || "-"})</option>`),
    ].join("");
    filterOwner.value = state.eventFilters.manager.ownerUserId || "";
  }
}


function refreshManagerCategoryL3(meta, selectedL3 = null) {
  const selectedOwner = getUserById(document.getElementById("managerEventOwner")?.value);
  const ownerDept = selectedOwner?.dept || "";
  const nature = normalizeEventNature(document.getElementById("managerEventNature")?.value);
  populateRuleItemOptions("manager", "MANAGER", "", selectedL3, ownerDept, nature);
}


function refreshManagerCategoryL2(meta, selectedL2 = null, selectedL3 = null) {
  const selectedL1 = document.getElementById("managerEventCategoryL1")?.value || "";
  const selectedOwner = getUserById(document.getElementById("managerEventOwner")?.value);
  const ownerDept = selectedOwner?.dept || "";
  const nature = normalizeEventNature(document.getElementById("managerEventNature")?.value);
  const selectedRuleId = Number(selectedL2 || selectedL3 || 0);
  populateRuleMinorOptions("manager", "MANAGER", selectedL1, selectedRuleId, ownerDept, nature);
  refreshManagerCategoryL3(meta, selectedL3);
}


function fillManagerCategoryOptions(selectedLeafId = null) {
  const selectedOwner = getUserById(document.getElementById("managerEventOwner")?.value);
  const ownerDept = selectedOwner?.dept || "";
  const selectedRule = findEventRuleById(selectedLeafId);
  const targetL1 = selectedRule ? buildRuleMajorKey(selectedRule) : "";
  const nature = normalizeEventNature(document.getElementById("managerEventNature")?.value);
  populateRuleMajorOptions("manager", "MANAGER", targetL1, ownerDept, nature);
  populateRuleMinorOptions("manager", "MANAGER", targetL1, selectedLeafId, ownerDept, nature);
  populateRuleItemOptions("manager", "MANAGER", "", selectedLeafId, ownerDept, nature);
}


function resetManagerEventForm() {
  state.editingManagerEventId = null;
  const form = document.getElementById("managerEventForm");
  if (!form) return;
  form.reset();
  const dateEl = document.getElementById("managerEventDate");
  if (dateEl) dateEl.value = new Date().toISOString().slice(0, 10);
  const natureEl = document.getElementById("managerEventNature");
  if (natureEl && !natureEl.value) {
    natureEl.value = "POSITIVE";
  }
  const submitBtn = document.getElementById("managerEventSubmitBtn");
  if (submitBtn) submitBtn.textContent = "保存事件";
  const cancelBtn = document.getElementById("managerCancelEventEditBtn");
  if (cancelBtn) cancelBtn.style.display = "none";
  const styleSummaryEl = document.getElementById("managerEventStyleSummaryExample");
  if (styleSummaryEl) styleSummaryEl.value = "";
  fillManagerOwnerOptions();
  fillManagerCategoryOptions();
}


async function submitManagerEvent(e) {
  e.preventDefault();
  if (!canManageManagerCenter()) {
    showToast("当前角色无管理者管理权限", true);
    return;
  }

  const ownerUserId = Number(document.getElementById("managerEventOwner").value);
  const scoreDelta = Number(document.getElementById("managerEventScore").value);
  const occurredAt = document.getElementById("managerEventDate").value;
  const description = (document.getElementById("managerEventDesc").value || "").trim();
  const styleSummaryExample = (document.getElementById("managerEventStyleSummaryExample").value || "").trim();
  const ruleId = document.getElementById("managerEventCategory").value
    ? Number(document.getElementById("managerEventCategory").value) : null;

  if (!Number.isFinite(ownerUserId) || ownerUserId <= 0) {
    showToast("请选择责任人", true);
    return;
  }
  if (!Number.isFinite(ruleId) || ruleId <= 0) {
    showToast("请选择序号2", true);
    return;
  }
  if (!Number.isFinite(scoreDelta) || scoreDelta === 0 || scoreDelta < -10 || scoreDelta > 10) {
    showToast("量化值必须在 -10 到 10 且不能为0", true);
    return;
  }
  if (!occurredAt) {
    showToast("请选择日期", true);
    return;
  }
  if (!description) {
    showToast("请输入描述", true);
    return;
  }

  const payload = {
    ownerUserId,
    ruleId,
    categoryId: null,
    categoryName: "",
    scoreDelta,
    occurredAt,
    description,
    styleSummaryExample,
  };

  const isEdit = state.editingManagerEventId !== null;
  const url = isEdit ? `/api/events/${state.editingManagerEventId}` : "/api/events";
  const method = isEdit ? "PUT" : "POST";

  try {
    await api(url, { method, body: payload });
    showToast(isEdit ? "管理者事件修改成功" : "管理者事件保存成功");
    resetManagerEventForm();
    await Promise.all([
      loadEvents(),
      loadUsers(),
      loadDashboard(),
      loadWarnings(),
      loadQuery(),
      loadManagerDynamics(),
      loadManagerEventManagement(),
    ]);
  } catch (err) {
    showToast(err.message, true);
  }
}

async function importManagerCategoryTemplate() {
  showToast("请在“事件规则管理”页面导入管理者规则");
}

function getManagerEventRows() {
  const managerIds = new Set(getManagerUsers().map(item => Number(item.id)));
  return (state.events || []).filter(event => managerIds.has(Number(event.ownerUserId)));
}

function renderManagerEventRows() {
  const body = document.getElementById("managerEventTable");
  if (!body) return;
  const rows = applyEventListFilter(getManagerEventRows(), state.eventFilters.manager);
  body.innerHTML = rows.map(row => {
    const actions = canManageManagerCenter()
      ? `<button type="button" onclick="editManagerEvent(${row.id})">编辑</button>
         <button type="button" onclick="deleteManagerEvent(${row.id})">删除</button>`
      : "-";
    const checked = state.selectedManagerEventIds.has(Number(row.id)) ? "checked" : "";
    return `<tr>
      <td><input type="checkbox" ${checked} onchange="toggleManagerEventSelection(${row.id}, this.checked)" /></td>
      <td>${row.id}</td>
      <td>${row.occurredAt || ""}</td>
      <td>${row.ownerName || ""}</td>
      <td>${row.dept || ""}</td>
      <td>${formatCategoryDisplay(row.categoryName || "未分类")}</td>
      <td>${row.scoreDelta ?? ""}</td>
      <td>${row.description || ""}</td>
      <td>${row.styleSummaryExample || ""}</td>
      <td>${actions}</td>
    </tr>`;
  }).join("");
  updateEventSelectAll("manager", rows);
}

function exportSelectedManagerEvents() {
  const rows = applyEventListFilter(getManagerEventRows(), state.eventFilters.manager)
    .filter(row => state.selectedManagerEventIds.has(Number(row.id)));
  if (rows.length === 0) {
    showToast("请先勾选要导出的事件", true);
    return;
  }
  exportEventRowsToCsv(rows, "管理者事件导出.csv");
  showToast(`已导出 ${rows.length} 条管理者事件`);
}

window.toggleManagerEventSelection = function toggleManagerEventSelection(eventId, checked) {
  setEventSelected("manager", eventId, !!checked);
  const rows = applyEventListFilter(getManagerEventRows(), state.eventFilters.manager);
  updateEventSelectAll("manager", rows);
};

window.toggleManagerEventSelectAll = function toggleManagerEventSelectAll(checked) {
  const rows = applyEventListFilter(getManagerEventRows(), state.eventFilters.manager);
  rows.forEach(row => setEventSelected("manager", row.id, !!checked));
  renderManagerEventRows();
};

function startEditManagerEvent(id) {
  const item = getManagerEventRows().find(event => Number(event.id) === Number(id));
  if (!item) {
    showToast("未找到该管理者事件", true);
    return;
  }
  state.editingManagerEventId = Number(item.id);
  fillManagerOwnerOptions();
  document.getElementById("managerEventOwner").value = String(item.ownerUserId ?? "");
  const matchedRule = findRuleForEventRow(item);
  document.getElementById("managerEventNature").value = normalizeEventNature(matchedRule?.eventNature || "POSITIVE");
  fillManagerCategoryOptions(matchedRule?.id != null ? Number(matchedRule.id) : null);
  document.getElementById("managerEventScore").value = item.scoreDelta ?? "";
  document.getElementById("managerEventDate").value = item.occurredAt || new Date().toISOString().slice(0, 10);
  document.getElementById("managerEventDesc").value = item.description || "";
  document.getElementById("managerEventStyleSummaryExample").value = item.styleSummaryExample || firstRuleStyleSummaryExample(matchedRule);
  const submitBtn = document.getElementById("managerEventSubmitBtn");
  if (submitBtn) submitBtn.textContent = "保存修改";
  const cancelBtn = document.getElementById("managerCancelEventEditBtn");
  if (cancelBtn) cancelBtn.style.display = "inline-flex";
  document.getElementById("manager-events").scrollIntoView({ behavior: "smooth", block: "start" });
}

window.editManagerEvent = function editManagerEvent(id) {
  if (!canManageManagerCenter()) return;
  startEditManagerEvent(id);
};

window.deleteManagerEvent = async function deleteManagerEvent(id) {
  if (!canManageManagerCenter()) return;
  if (!window.confirm("确认删除该管理者事件？")) return;
  try {
    await api(`/api/events/${id}`, { method: "DELETE" });
    showToast("管理者事件删除成功");
    if (state.editingManagerEventId === Number(id)) {
      resetManagerEventForm();
    }
    await Promise.all([
      loadEvents(),
      loadUsers(),
      loadDashboard(),
      loadWarnings(),
      loadQuery(),
      loadManagerDynamics(),
      loadManagerEventManagement(),
    ]);
  } catch (e) {
    showToast(e.message, true);
  }
};

async function loadManagerDynamics() {
  const noPermission = document.getElementById("managerDynamicsNoPermission");
  const main = document.getElementById("managerDynamicsMain");
  if (!canManageManagerCenter()) {
    if (noPermission) noPermission.style.display = "block";
    if (main) main.style.display = "none";
    return;
  }
  if (noPermission) noPermission.style.display = "none";
  if (main) main.style.display = "block";

  await Promise.all([loadUsers(), loadEventRules(), loadEvents()]);
  disposeUnusedCharts(["managerTrendChart", "managerCategoryPiePositive", "managerCategoryPieAlert", "managerBehaviorPositiveChart", "managerBehaviorAlertChart"]);
  updateManagerFilterOptions();

  const params = buildManagerAnalyticsParams();
  const behaviorParams = new URLSearchParams(params.toString());
  const behaviorPositiveParams = new URLSearchParams(behaviorParams.toString());
  behaviorPositiveParams.set("eventNature", "POSITIVE");
  const behaviorAlertParams = new URLSearchParams(behaviorParams.toString());
  behaviorAlertParams.set("eventNature", "ALERT");
  const [trendSeries, positivePie, alertPie, behaviorPositiveStats, behaviorAlertStats] = await Promise.all([
    buildManagerTrendSeries(),
    api(`/api/analytics/event-distribution?${buildManagerDistributionParams("POSITIVE").toString()}`),
    api(`/api/analytics/event-distribution?${buildManagerDistributionParams("ALERT").toString()}`),
    api(`/api/analytics/behavior-dynamics?${behaviorPositiveParams.toString()}`),
    api(`/api/analytics/behavior-dynamics?${behaviorAlertParams.toString()}`),
  ]);
  renderTrend(trendSeries, "managerTrendChart");
  renderEventPie(positivePie, "managerCategoryPiePositive");
  renderEventPie(alertPie, "managerCategoryPieAlert");
  renderBehaviorDynamics(behaviorPositiveStats, "managerBehaviorPositiveChart");
  renderBehaviorDynamics(behaviorAlertStats, "managerBehaviorAlertChart");
  renderManagerSummaryCards(getManagerDynamicsRows());
  renderManagerLeaderboard();
  resizeCharts();
}

async function loadManagerEventManagement() {
  const noPermission = document.getElementById("managerEventsNoPermission");
  const main = document.getElementById("managerEventsMain");
  if (!canManageManagerCenter()) {
    if (noPermission) noPermission.style.display = "block";
    if (main) main.style.display = "none";
    return;
  }
  if (noPermission) noPermission.style.display = "none";
  if (main) main.style.display = "block";

  await Promise.all([loadUsers(), loadEventRules(), loadEvents()]);
  if (state.editingManagerEventId == null) {
    resetManagerEventForm();
  } else {
    fillManagerOwnerOptions();
    fillManagerCategoryOptions();
  }
  renderManagerEventRows();
}

async function loadUsers() {
  try {
    state.users = await api("/api/users");
    fillOwnerOptions();
    fillManagerOwnerOptions();
    syncEventFilterInputs();
  } catch (e) {
    state.users = [];
  }
}

async function loadCategories() {
  try {
    state.categories = await api("/api/categories");
  } catch (e) {
    state.categories = [];
  }
}

async function loadEventRules() {
  try {
    state.eventRules = await api("/api/event-rules");
  } catch (e) {
    state.eventRules = [];
  }
}

function updateDistributionFilterOptions() {
  const startEl = document.getElementById("distributionStart");
  const endEl = document.getElementById("distributionEnd");
  if (!startEl || !endEl) return;

  const today = new Date().toISOString().slice(0, 10);
  if (!state.dashboard.distributionEnd) state.dashboard.distributionEnd = today;
  if (!state.dashboard.distributionStart) {
    const start = new Date();
    start.setDate(start.getDate() - 30);
    state.dashboard.distributionStart = start.toISOString().slice(0, 10);
  }
  startEl.value = state.dashboard.distributionStart;
  endEl.value = state.dashboard.distributionEnd;
}

function updateBehaviorFilterOptions() {
  const startEl = document.getElementById("behaviorStart");
  const endEl = document.getElementById("behaviorEnd");
  const deptEl = document.getElementById("behaviorDeptSelect");
  if (!startEl || !endEl || !deptEl) return;

  const today = new Date().toISOString().slice(0, 10);
  if (!state.dashboard.behaviorEnd) state.dashboard.behaviorEnd = today;
  if (!state.dashboard.behaviorStart) {
    const start = new Date();
    start.setDate(start.getDate() - 30);
    state.dashboard.behaviorStart = start.toISOString().slice(0, 10);
  }

  const depts = collectDashboardDepts();
  if (isRootAdmin()) {
    if (state.dashboard.behaviorDept && !depts.includes(state.dashboard.behaviorDept)) {
      state.dashboard.behaviorDept = "";
    }
    deptEl.innerHTML = [
      '<option value="">全部科室</option>',
      ...depts.map(dept => `<option value="${dept}">${dept}</option>`),
    ].join("");
    deptEl.disabled = false;
    deptEl.value = state.dashboard.behaviorDept || "";
  } else {
    const myDept = (state.me?.dept || "").trim();
    const fallbackDept = depts.find(Boolean) || myDept;
    const fixedDept = (state.dashboard.selectedDept && depts.includes(state.dashboard.selectedDept))
      ? state.dashboard.selectedDept
      : fallbackDept;
    state.dashboard.behaviorDept = fixedDept || "";
    deptEl.innerHTML = fixedDept
      ? `<option value="${fixedDept}">${fixedDept}</option>`
      : '<option value="">全部科室</option>';
    deptEl.disabled = true;
    deptEl.value = fixedDept || "";
  }

  startEl.value = state.dashboard.behaviorStart;
  endEl.value = state.dashboard.behaviorEnd;
}

function normalizeCategoryParentId(parentId) {
  const value = Number(parentId || 0);
  return Number.isFinite(value) && value > 0 ? value : 0;
}

function buildCategoryMeta() {
  const list = Array.isArray(state.categories) ? state.categories : [];
  const byId = new Map();
  const parentById = new Map();
  list.forEach(item => {
    const id = Number(item && item.id);
    if (Number.isFinite(id) && id > 0) {
      byId.set(id, item);
    }
  });

  const childrenByParent = new Map();
  const pushChild = (parentId, item) => {
    if (!childrenByParent.has(parentId)) {
      childrenByParent.set(parentId, []);
    }
    childrenByParent.get(parentId).push(item);
  };

  list.forEach(item => {
    const id = Number(item && item.id);
    if (!Number.isFinite(id) || id <= 0) return;
    let parentId = normalizeCategoryParentId(item.parentId);
    if (parentId !== 0 && !byId.has(parentId)) {
      parentId = 0;
    }
    parentById.set(id, parentId);
    pushChild(parentId, item);
  });

  childrenByParent.forEach(children => {
    children.sort((a, b) => {
      const sortA = Number(a.sort || 0);
      const sortB = Number(b.sort || 0);
      if (sortA !== sortB) return sortA - sortB;
      return Number(a.id) - Number(b.id);
    });
  });

  const depthById = new Map();
  const pathById = new Map();
  const visited = new Set();

  const walk = (parentId, parentDepth, parentPath) => {
    const children = childrenByParent.get(parentId) || [];
    children.forEach(item => {
      const id = Number(item.id);
      if (!Number.isFinite(id) || id <= 0 || visited.has(id)) return;
      visited.add(id);
      const name = String(item.name || "").trim();
      const path = name ? [...parentPath, name] : parentPath.slice();
      depthById.set(id, parentDepth + 1);
      pathById.set(id, path.join(" / "));
      walk(id, parentDepth + 1, path);
    });
  };

  walk(0, 0, []);

  list.forEach(item => {
    const id = Number(item && item.id);
    if (!Number.isFinite(id) || id <= 0 || visited.has(id)) return;
    const name = String(item.name || "").trim();
    depthById.set(id, 1);
    pathById.set(id, name);
  });

  return { byId, depthById, pathById, parentById, childrenByParent };
}

function fillOwnerOptions() {
  const select = document.getElementById("eventOwner");
  const users = getManagedStaffUsers();
  if (select) {
    select.innerHTML = users.map(u => `<option value="${u.id}">${u.name}(${u.dept || "-"})</option>`).join("");
  }
  const filterOwner = document.getElementById("staffEventFilterOwner");
  if (filterOwner) {
    filterOwner.innerHTML = [
      '<option value="">全部责任人</option>',
      ...users.map(u => `<option value="${u.id}">${u.name}(${u.dept || "-"})</option>`),
    ].join("");
    filterOwner.value = state.eventFilters.staff.ownerUserId || "";
  }
}

function compareNaturalText(a, b) {
  return (a || "").toString().localeCompare((b || "").toString(), "zh-CN", { numeric: true, sensitivity: "base" });
}

function getSelectedOwnerRole() {
  const ownerId = Number(document.getElementById("eventOwner")?.value || 0);
  if (!Number.isFinite(ownerId) || ownerId <= 0) return null;
  const owner = (state.users || []).find(item => Number(item.id) === ownerId);
  return owner ? owner.role : null;
}

function getUserById(userId) {
  const id = Number(userId || 0);
  if (!Number.isFinite(id) || id <= 0) return null;
  return (state.users || []).find(item => Number(item.id) === id) || null;
}

function isManagerEventRecord(event) {
  const owner = getUserById(event?.ownerUserId);
  if (owner) return isManagerRole(owner.role);
  return false;
}

function scoreRuleDeptFit(ruleDept, rowDept) {
  const ruleDeptValue = String(ruleDept || "").trim();
  const rowDeptValue = String(rowDept || "").trim();
  if (!ruleDeptValue) return 1;
  return deptMatches(ruleDeptValue, rowDeptValue) ? 2 : 0;
}

function inferRuleByCategoryText(row) {
  const categoryText = String(row?.categoryName || "").trim();
  if (!categoryText) return null;
  const scope = isManagerEventRecord(row) ? "MANAGER" : "STAFF";
  const rowDept = String(row?.dept || "").trim();

  const legacy = parseLegacyRuleCategoryLabel(categoryText);
  if (legacy) {
    const matchedLegacy = (state.eventRules || [])
      .filter(rule => normalizeRuleScope(rule?.ruleScope) === scope)
      .filter(rule => normalizeEventNature(rule?.eventNature) === legacy.nature)
      .filter(rule => String(rule?.majorCategory || "").trim() === legacy.major)
      .filter(rule => String(rule?.minorCategory || "").trim() === legacy.minor)
      .map(rule => ({ rule, score: scoreRuleDeptFit(rule?.dept, rowDept) }))
      .filter(item => item.score > 0)
      .sort((a, b) => {
        if (a.score !== b.score) return b.score - a.score;
        return Number(a.rule?.id || 0) - Number(b.rule?.id || 0);
      })[0];
    if (matchedLegacy?.rule) return matchedLegacy.rule;
  }

  const matchedDisplay = (state.eventRules || [])
    .filter(rule => normalizeRuleScope(rule?.ruleScope) === scope)
    .filter(rule => buildRuleSceneIndicatorLabel(rule) === categoryText)
    .map(rule => ({ rule, score: scoreRuleDeptFit(rule?.dept, rowDept) }))
    .filter(item => item.score > 0)
    .sort((a, b) => {
      if (a.score !== b.score) return b.score - a.score;
      return Number(a.rule?.id || 0) - Number(b.rule?.id || 0);
    })[0];
  return matchedDisplay?.rule || null;
}

function findRuleForEventRow(row) {
  const direct = findEventRuleById(row?.ruleId);
  if (direct) return direct;
  return inferRuleByCategoryText(row);
}

function getStaffEventRows(rows) {
  return (rows || []).filter(event => !isManagerEventRecord(event));
}

function getEventNatureByRow(row) {
  const rule = findRuleForEventRow(row);
  if (rule && rule.eventNature) return normalizeEventNature(rule.eventNature);
  return Number(row?.scoreDelta || 0) >= 0 ? "POSITIVE" : "ALERT";
}

function applyEventListFilter(rows, filterState) {
  const filter = filterState || {};
  const ownerUserId = Number(filter.ownerUserId || 0);
  const nature = normalizeEventNature(filter.nature || "");
  const start = String(filter.start || "").trim();
  const end = String(filter.end || "").trim();
  const keyword = String(filter.keyword || "").trim();
  return (rows || []).filter(row => {
    if (ownerUserId > 0 && Number(row.ownerUserId) !== ownerUserId) return false;
    if (filter.nature && getEventNatureByRow(row) !== nature) return false;
    if (start && String(row.occurredAt || "") < start) return false;
    if (end && String(row.occurredAt || "") > end) return false;
    if (!keyword) return true;
    const text = `${row.ownerName || ""} ${row.categoryName || ""} ${row.description || ""} ${row.styleSummaryExample || ""} ${row.dept || ""}`;
    return text.includes(keyword);
  });
}

function pruneEventSelections() {
  const staffIds = new Set(getStaffEventRows(state.events).map(row => Number(row.id)).filter(id => Number.isFinite(id) && id > 0));
  const managerIds = new Set(getManagerEventRows().map(row => Number(row.id)).filter(id => Number.isFinite(id) && id > 0));
  state.selectedStaffEventIds = new Set([...state.selectedStaffEventIds].filter(id => staffIds.has(Number(id))));
  state.selectedManagerEventIds = new Set([...state.selectedManagerEventIds].filter(id => managerIds.has(Number(id))));
}

function selectedEventSet(kind) {
  return kind === "manager" ? state.selectedManagerEventIds : state.selectedStaffEventIds;
}

function setEventSelected(kind, eventId, checked) {
  const id = Number(eventId || 0);
  if (!Number.isFinite(id) || id <= 0) return;
  const selected = selectedEventSet(kind);
  if (checked) {
    selected.add(id);
  } else {
    selected.delete(id);
  }
}

function updateEventSelectAll(kind, rows) {
  const checkboxId = kind === "manager" ? "managerEventSelectAll" : "staffEventSelectAll";
  const checkbox = document.getElementById(checkboxId);
  if (!checkbox) return;
  const idList = (rows || []).map(row => Number(row.id)).filter(id => Number.isFinite(id) && id > 0);
  const selected = selectedEventSet(kind);
  const checkedCount = idList.filter(id => selected.has(id)).length;
  checkbox.checked = idList.length > 0 && checkedCount === idList.length;
  checkbox.indeterminate = checkedCount > 0 && checkedCount < idList.length;
}

function exportEventRowsToCsv(rows, fileName) {
  const list = rows || [];
  if (list.length === 0) {
    showToast("没有可导出的事件", true);
    return;
  }
  const dataRows = [
    ["ID", "日期", "责任人", "科室", "事件性质", "分类", "分值", "描述", "作风总结实例"],
    ...list.map(row => [
      row.id ?? "",
      row.occurredAt || "",
      row.ownerName || "",
      row.dept || "",
      eventNatureLabel(getEventNatureByRow(row)),
      formatCategoryDisplay(row.categoryName || "未分类"),
      row.scoreDelta ?? "",
      row.description || "",
      row.styleSummaryExample || "",
    ]),
  ];
  const csv = dataRows.map(line => line.map(value => `"${String(value ?? "").replace(/"/g, '""')}"`).join(",")).join("\r\n");
  const blob = new Blob([`\uFEFF${csv}`], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = fileName;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

function exportSelectedStaffEvents() {
  const rows = applyEventListFilter(getStaffEventRows(state.events), state.eventFilters.staff)
    .filter(row => state.selectedStaffEventIds.has(Number(row.id)));
  if (rows.length === 0) {
    showToast("请先勾选要导出的事件", true);
    return;
  }
  exportEventRowsToCsv(rows, "一线事件导出.csv");
  showToast(`已导出 ${rows.length} 条一线事件`);
}

window.toggleStaffEventSelection = function toggleStaffEventSelection(eventId, checked) {
  setEventSelected("staff", eventId, !!checked);
  const rows = applyEventListFilter(getStaffEventRows(state.events), state.eventFilters.staff);
  updateEventSelectAll("staff", rows);
};

window.toggleStaffEventSelectAll = function toggleStaffEventSelectAll(checked) {
  const rows = applyEventListFilter(getStaffEventRows(state.events), state.eventFilters.staff);
  rows.forEach(row => setEventSelected("staff", row.id, !!checked));
  renderStaffEventRows();
};

function renderStaffEventRows() {
  const rows = applyEventListFilter(getStaffEventRows(state.events), state.eventFilters.staff);
  renderEventRows(rows, "eventTable");
  updateEventSelectAll("staff", rows);
}

function getSelectedOwnerDept() {
  const owner = getUserById(document.getElementById("eventOwner")?.value);
  return owner?.dept || "";
}

function normalizeRuleScope(scope) {
  return String(scope || "STAFF").trim().toUpperCase() === "MANAGER" ? "MANAGER" : "STAFF";
}

function normalizeEventNature(nature) {
  return String(nature || "POSITIVE").trim().toUpperCase() === "ALERT" ? "ALERT" : "POSITIVE";
}

function normalizeRuleDept(dept) {
  const raw = String(dept || "").trim();
  if (!raw) return "";
  return raw
    .replace(/\s+/g, "")
    .replace(/[（(]/g, "")
    .replace(/[）)]/g, "")
    .replace(/党总支委员会/g, "党总支")
    .replace(/党总支部/g, "党总支")
    .replace(/党总支/g, "")
    .replace(/党支部委员会/g, "党支部")
    .replace(/党支部/g, "")
    .replace(/支部/g, "")
    .trim();
}

function deptMatches(leftDept, rightDept) {
  const left = normalizeRuleDept(leftDept);
  const right = normalizeRuleDept(rightDept);
  if (!left || !right) return false;
  if (left === right) return true;
  return left.includes(right) || right.includes(left);
}

function getEventCategoryScope() {
  const ownerRole = getSelectedOwnerRole();
  return isManagerRole(ownerRole) ? "MANAGER" : "STAFF";
}

function findEventRuleById(ruleId) {
  const id = Number(ruleId || 0);
  if (!Number.isFinite(id) || id <= 0) return null;
  return (state.eventRules || []).find(item => Number(item.id) === id) || null;
}

function getRuleFormElements(formType) {
  const isManager = formType === "manager";
  return {
    l1: document.getElementById(isManager ? "managerEventCategoryL1" : "eventCategoryL1"),
    l2: document.getElementById(isManager ? "managerEventCategoryL2" : "eventCategoryL2"),
    item: document.getElementById(isManager ? "managerEventCategory" : "eventCategory"),
    preview: document.getElementById(isManager ? "managerEventRulePreview" : "eventRulePreview"),
    nature: document.getElementById(isManager ? "managerEventNature" : "eventNature"),
    scene: document.getElementById(isManager ? "managerEventSceneText" : "eventSceneText"),
    indicator: document.getElementById(isManager ? "managerEventIndicatorText" : "eventIndicatorText"),
    scoreHint: document.getElementById(isManager ? "managerEventScoreHint" : "eventScoreHint"),
    styleSummary: document.getElementById(isManager ? "managerEventStyleSummaryExample" : "eventStyleSummaryExample"),
  };
}

function truncateRuleLabel(text, maxLen = 18) {
  const value = String(text || "").trim();
  if (!value) return "";
  if (value.length <= maxLen) return value;
  return `${value.slice(0, maxLen)}...`;
}

function buildRuleMajorKey(rule) {
  const major = (rule?.majorCategory || "").trim();
  const scene = (rule?.sceneText || "").trim();
  return `${major}\u0001${scene}`;
}

function parseRuleMajorKey(key) {
  const raw = String(key || "");
  const idx = raw.indexOf("\u0001");
  if (idx < 0) return { major: raw.trim(), scene: "" };
  return {
    major: raw.slice(0, idx).trim(),
    scene: raw.slice(idx + 1).trim(),
  };
}

function buildRuleMajorLabel(rule) {
  const major = (rule?.majorCategory || "").trim();
  const scene = (rule?.sceneText || "").trim();
  const sceneText = scene ? truncateRuleLabel(scene) : "-";
  return `${major} - ${sceneText}`;
}

function buildRuleMinorLabel(rule) {
  const minor = (rule?.minorCategory || "").trim();
  const indicator = (rule?.indicatorText || "").trim();
  const indicatorText = indicator ? truncateRuleLabel(indicator) : "-";
  return `${minor} - ${indicatorText}`;
}

function getApplicableEventRules(scope, nature, ownerDept = "") {
  const targetScope = normalizeRuleScope(scope);
  const targetNature = normalizeEventNature(nature);
  const targetDept = normalizeRuleDept(ownerDept);
  return (state.eventRules || [])
    .filter(rule => rule && rule.enabled !== false)
    .filter(rule => normalizeRuleScope(rule.ruleScope) === targetScope)
    .filter(rule => normalizeEventNature(rule.eventNature) === targetNature)
    .filter(rule => {
      const ruleDept = normalizeRuleDept(rule.dept);
      if (!ruleDept) return true;
      return !!targetDept && deptMatches(ruleDept, targetDept);
    })
    .sort((a, b) => {
      const deptA = normalizeRuleDept(a.dept);
      const deptB = normalizeRuleDept(b.dept);
      if (targetDept) {
        const exactA = deptMatches(deptA, targetDept) ? 1 : 0;
        const exactB = deptMatches(deptB, targetDept) ? 1 : 0;
        if (exactA !== exactB) return exactB - exactA;
      }
      const majorCmp = compareNaturalText(a.majorCategory || "", b.majorCategory || "");
      if (majorCmp !== 0) return majorCmp;
      const minorCmp = compareNaturalText(a.minorCategory || "", b.minorCategory || "");
      if (minorCmp !== 0) return minorCmp;
      const sortA = Number(a.sort || 0);
      const sortB = Number(b.sort || 0);
      if (sortA !== sortB) return sortA - sortB;
      return Number(a.id || 0) - Number(b.id || 0);
    });
}

function updateRuleHintFields(formType, rule) {
  const refs = getRuleFormElements(formType);
  if (refs.preview) {
    if (!rule) {
      refs.preview.value = "";
    } else {
      refs.preview.value = buildRuleSceneIndicatorLabel(rule);
    }
  }
  if (refs.scene) refs.scene.value = rule?.sceneText || "";
  if (refs.indicator) refs.indicator.value = rule?.indicatorText || "";
  if (refs.scoreHint) refs.scoreHint.value = rule?.scoreHint || "";
  if (refs.styleSummary) refs.styleSummary.value = firstRuleStyleSummaryExample(rule);
}

function populateRuleMajorOptions(formType, scope, selectedMajorKey = "", ownerDept = "", nature = "POSITIVE") {
  const refs = getRuleFormElements(formType);
  if (!refs.l1) return;
  const rules = getApplicableEventRules(scope, nature, ownerDept);
  const majorMap = new Map();
  rules.forEach(rule => {
    const key = buildRuleMajorKey(rule);
    if (!majorMap.has(key)) {
      majorMap.set(key, rule);
    }
  });
  const majorKeys = [...majorMap.keys()]
    .filter(key => parseRuleMajorKey(key).major)
    .sort((a, b) => {
      const pa = parseRuleMajorKey(a);
      const pb = parseRuleMajorKey(b);
      const majorCmp = compareNaturalText(pa.major, pb.major);
      if (majorCmp !== 0) return majorCmp;
      return compareNaturalText(pa.scene, pb.scene);
    });
  refs.l1.innerHTML = [
    '<option value="">请选择序号1</option>',
    ...majorKeys.map(key => `<option value="${key}">${buildRuleMajorLabel(majorMap.get(key))}</option>`),
  ].join("");
  if (selectedMajorKey && majorKeys.includes(selectedMajorKey)) {
    refs.l1.value = selectedMajorKey;
  } else {
    refs.l1.value = "";
  }
}

function populateRuleMinorOptions(formType, scope, selectedMajorKey = "", selectedRuleId = null, ownerDept = "", nature = "POSITIVE") {
  const refs = getRuleFormElements(formType);
  if (!refs.l2) return;
  const majorKey = selectedMajorKey || refs.l1?.value || "";
  const majorParts = parseRuleMajorKey(majorKey);
  const rules = getApplicableEventRules(scope, nature, ownerDept)
    .filter(rule => (rule.majorCategory || "").trim() === majorParts.major)
    .filter(rule => (rule.sceneText || "").trim() === majorParts.scene);
  refs.l2.innerHTML = [
    '<option value="">请选择序号2</option>',
    ...rules.map(rule => `<option value="${rule.id}">${buildRuleMinorLabel(rule)}</option>`),
  ].join("");
  const selectedId = Number(selectedRuleId || refs.l2.value || 0);
  if (Number.isFinite(selectedId) && selectedId > 0 && rules.some(rule => Number(rule.id) === selectedId)) {
    refs.l2.value = String(selectedId);
  } else {
    refs.l2.value = "";
  }
}

function populateRuleItemOptions(formType, scope, _selectedMinor = "", selectedRuleId = null, ownerDept = "", nature = "POSITIVE") {
  const refs = getRuleFormElements(formType);
  if (!refs.item) return;
  const majorKey = refs.l1?.value || "";
  const majorParts = parseRuleMajorKey(majorKey);
  const rules = getApplicableEventRules(scope, nature, ownerDept)
    .filter(rule => (rule.majorCategory || "").trim() === majorParts.major)
    .filter(rule => (rule.sceneText || "").trim() === majorParts.scene);

  refs.item.innerHTML = [
    '<option value="">请选择规则条目</option>',
    ...rules.map(rule => `<option value="${rule.id}">${buildRuleMinorLabel(rule)}</option>`),
  ].join("");

  const selected = Number(selectedRuleId || refs.l2?.value || refs.item.value || 0);
  if (Number.isFinite(selected) && selected > 0 && rules.some(rule => Number(rule.id) === selected)) {
    refs.item.value = String(selected);
    if (refs.l2) refs.l2.value = String(selected);
  } else {
    refs.item.value = "";
    if (refs.l2) refs.l2.value = "";
  }
  const rule = findEventRuleById(refs.item.value);
  updateRuleHintFields(formType, rule);
}

function refreshEventCategoryL3(meta, targetScope, selectedL3 = null) {
  const ownerDept = getSelectedOwnerDept();
  const nature = normalizeEventNature(document.getElementById("eventNature")?.value);
  populateRuleItemOptions("event", targetScope, "", selectedL3, ownerDept, nature);
}

function refreshEventCategoryL2(meta, targetScope, selectedL2 = null, selectedL3 = null) {
  const ownerDept = getSelectedOwnerDept();
  const nature = normalizeEventNature(document.getElementById("eventNature")?.value);
  const selectedL1 = document.getElementById("eventCategoryL1")?.value || "";
  const selectedRuleId = Number(selectedL2 || selectedL3 || 0);
  populateRuleMinorOptions("event", targetScope, selectedL1, selectedRuleId, ownerDept, nature);
  refreshEventCategoryL3(meta, targetScope, selectedL3);
}

function fillCategoryOptions(selectedLeafId = null) {
  const targetScope = getEventCategoryScope();
  const ownerDept = getSelectedOwnerDept();
  const nature = normalizeEventNature(document.getElementById("eventNature")?.value);
  const selectedRule = findEventRuleById(selectedLeafId);
  const targetL1 = selectedRule ? buildRuleMajorKey(selectedRule) : "";
  populateRuleMajorOptions("event", targetScope, targetL1, ownerDept, nature);
  populateRuleMinorOptions("event", targetScope, targetL1, selectedLeafId, ownerDept, nature);
  populateRuleItemOptions("event", targetScope, "", selectedLeafId, ownerDept, nature);
}

function getCategoryIdByName(name) {
  if (!name) return null;
  const normalized = String(name).trim();
  const meta = buildCategoryMeta();
  const item = state.categories.find(c => {
    const id = Number(c && c.id);
    if (!Number.isFinite(id) || id <= 0) return false;
    return c.name === normalized || (meta.pathById.get(id) || "") === normalized;
  });
  return item ? Number(item.id) : null;
}

function applyEventFormPermission() {
  const disabled = !canManageEvents();
  ["eventOwner", "eventNature", "eventCategoryL1", "eventCategoryL2", "eventCategory", "eventScore", "eventDate", "eventDesc", "eventStyleSummaryExample", "eventSubmitBtn", "importEventBtn"].forEach(id => {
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
    tip.textContent = "当前角色仅可查看，无法编辑事件。";
    document.getElementById("eventForm").appendChild(tip);
  }
}

function resetEventForm() {
  state.editingEventId = null;
  const form = document.getElementById("eventForm");
  form.reset();
  const natureEl = document.getElementById("eventNature");
  if (natureEl && !natureEl.value) {
    natureEl.value = "POSITIVE";
  }
  document.getElementById("eventDate").value = new Date().toISOString().slice(0, 10);
  const styleSummaryEl = document.getElementById("eventStyleSummaryExample");
  if (styleSummaryEl) styleSummaryEl.value = "";
  fillCategoryOptions();
  document.getElementById("eventSubmitBtn").textContent = "保存事件";
  document.getElementById("cancelEventEditBtn").style.display = "none";
}

function startEditEvent(id) {
  const item = getStaffEventRows(state.events).find(e => Number(e.id) === Number(id));
  if (!item) {
    showToast("未找到该事件", true);
    return;
  }
  state.editingEventId = Number(item.id);
  document.getElementById("eventOwner").value = String(item.ownerUserId ?? "");
  const matchedRule = findRuleForEventRow(item);
  document.getElementById("eventNature").value = normalizeEventNature(matchedRule?.eventNature || "POSITIVE");
  fillCategoryOptions(matchedRule?.id != null ? Number(matchedRule.id) : null);
  document.getElementById("eventScore").value = item.scoreDelta ?? "";
  document.getElementById("eventDate").value = item.occurredAt || new Date().toISOString().slice(0, 10);
  document.getElementById("eventDesc").value = item.description || "";
  document.getElementById("eventStyleSummaryExample").value = item.styleSummaryExample || firstRuleStyleSummaryExample(matchedRule);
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
  if (!window.confirm("确认删除该事件？")) return;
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
    const checked = state.selectedStaffEventIds.has(Number(r.id)) ? "checked" : "";
    return `<tr>
      <td><input type="checkbox" ${checked} onchange="toggleStaffEventSelection(${r.id}, this.checked)" /></td>
      <td>${r.id}</td>
      <td>${r.occurredAt || ""}</td>
      <td>${r.ownerName || ""}</td>
      <td>${r.dept || ""}</td>
      <td>${formatCategoryDisplay(r.categoryName || "未分类")}</td>
      <td>${r.scoreDelta ?? ""}</td>
      <td>${r.description || ""}</td>
      <td>${r.styleSummaryExample || ""}</td>
      <td>${actions}</td>
    </tr>`;
  }).join("");
}

function renderQueryRows(rows) {
  document.getElementById("queryTable").innerHTML = rows.map(r => `
    <tr>
      <td>${r.occurredAt || ""}</td>
      <td>${r.ownerName || ""}</td>
      <td>${formatCategoryDisplay(r.categoryName || "未分类")}</td>
      <td>${r.scoreDelta ?? ""}</td>
      <td>${r.description || ""}</td>
    </tr>
  `).join("");
}

function collectSummaryDepts() {
  const eventDepts = (state.events || []).map(item => item.dept).filter(Boolean);
  const userDepts = (state.users || []).map(item => item.dept).filter(Boolean);
  return [...new Set([...eventDepts, ...userDepts])].sort(compareNaturalText);
}

function ensureSummaryDefaults() {
  const today = new Date().toISOString().slice(0, 10);
  if (!state.summary.end) state.summary.end = today;
  if (!state.summary.start) {
    const start = new Date();
    start.setDate(start.getDate() - 30);
    state.summary.start = start.toISOString().slice(0, 10);
  }
  if (!isRootAdmin()) {
    state.summary.dept = state.me?.dept || "";
  }
}

function applySummaryInputs() {
  ensureSummaryDefaults();
  const startEl = document.getElementById("summaryStart");
  const endEl = document.getElementById("summaryEnd");
  const deptWrap = document.getElementById("summaryDeptWrap");
  const deptSelect = document.getElementById("summaryDeptSelect");
  if (startEl) startEl.value = state.summary.start || "";
  if (endEl) endEl.value = state.summary.end || "";
  if (deptWrap) deptWrap.style.display = isRootAdmin() ? "inline-flex" : "none";
  if (deptSelect) {
    const depts = collectSummaryDepts();
    deptSelect.innerHTML = [
      '<option value="">全部科室</option>',
      ...depts.map(dept => `<option value="${dept}">${dept}</option>`),
    ].join("");
    if (!isRootAdmin()) {
      deptSelect.value = state.me?.dept || "";
      deptSelect.disabled = true;
    } else {
      if (state.summary.dept && !depts.includes(state.summary.dept)) state.summary.dept = "";
      deptSelect.value = state.summary.dept || "";
      deptSelect.disabled = false;
    }
  }
}

function filterSummaryRows(rows) {
  const start = state.summary.start || "";
  const end = state.summary.end || "";
  const targetDept = isRootAdmin() ? (state.summary.dept || "") : (state.me?.dept || "");
  return (rows || []).filter(row => {
    const occurredAt = String(row.occurredAt || "");
    if (start && occurredAt < start) return false;
    if (end && occurredAt > end) return false;
    if (targetDept && !deptMatches(row.dept, targetDept)) return false;
    return true;
  });
}

function renderFunctionSummaryRows(rows) {
  const cards = document.getElementById("functionSummaryCards");
  const table = document.getElementById("functionSummaryTable");
  if (!cards || !table) return;
  const total = rows.length;
  const positiveCount = rows.filter(item => getEventNatureByRow(item) === "POSITIVE").length;
  const alertCount = rows.filter(item => getEventNatureByRow(item) === "ALERT").length;
  const totalScore = rows.reduce((sum, item) => sum + (Number(item.scoreDelta) || 0), 0);
  cards.innerHTML = [
    { label: "事件总数", value: total },
    { label: "正面问题", value: positiveCount },
    { label: "苗头问题", value: alertCount },
    { label: "量化值合计", value: formatMonthScore(totalScore) },
  ].map(item => `<div class="card"><div class="label">${item.label}</div><div class="value">${item.value}</div></div>`).join("");

  const byOwner = new Map();
  rows.forEach(row => {
    const key = `${row.ownerUserId || 0}`;
    if (!byOwner.has(key)) {
      byOwner.set(key, {
        ownerName: row.ownerName || "-",
        dept: row.dept || "-",
        total: 0,
        positive: 0,
        alert: 0,
        score: 0,
      });
    }
    const item = byOwner.get(key);
    item.total += 1;
    if (getEventNatureByRow(row) === "POSITIVE") item.positive += 1;
    if (getEventNatureByRow(row) === "ALERT") item.alert += 1;
    item.score += Number(row.scoreDelta) || 0;
  });
  const list = [...byOwner.values()].sort((a, b) => {
    if (b.total !== a.total) return b.total - a.total;
    return compareNaturalText(a.ownerName, b.ownerName);
  });

  if (list.length === 0) {
    table.innerHTML = '<tr><td colspan="6">当前条件下暂无数据</td></tr>';
    return;
  }
  table.innerHTML = list.map(item => `
    <tr>
      <td>${item.ownerName}</td>
      <td>${item.dept}</td>
      <td>${item.total}</td>
      <td>${item.positive}</td>
      <td>${item.alert}</td>
      <td>${formatMonthScore(item.score)}</td>
    </tr>
  `).join("");
}

function runFunctionSummary() {
  const startEl = document.getElementById("summaryStart");
  const endEl = document.getElementById("summaryEnd");
  const deptEl = document.getElementById("summaryDeptSelect");
  state.summary.start = startEl?.value || "";
  state.summary.end = endEl?.value || "";
  state.summary.dept = isRootAdmin() ? (deptEl?.value || "") : (state.me?.dept || "");
  const rows = filterSummaryRows(state.events || []);
  renderFunctionSummaryRows(rows);
  return rows;
}

async function loadFunctionSummaryPage() {
  const noPermission = document.getElementById("functionSummaryNoPermission");
  const main = document.getElementById("functionSummaryMain");
  if (!canViewFunctionSummary()) {
    if (noPermission) noPermission.style.display = "block";
    if (main) main.style.display = "none";
    return;
  }
  if (noPermission) noPermission.style.display = "none";
  if (main) main.style.display = "block";
  await Promise.all([loadUsers(), loadEventRules(), loadEvents()]);
  applySummaryInputs();
  runFunctionSummary();
}

function parseFilenameFromDisposition(disposition) {
  const text = String(disposition || "");
  const utf8Match = text.match(/filename\*=UTF-8''([^;]+)/i);
  if (utf8Match && utf8Match[1]) {
    try {
      return decodeURIComponent(utf8Match[1]);
    } catch (e) {
      return utf8Match[1];
    }
  }
  const plainMatch = text.match(/filename="?([^\";]+)"?/i);
  if (plainMatch && plainMatch[1]) return plainMatch[1];
  return "";
}

async function exportPhaseSummaryDocument() {
  if (!canViewFunctionSummary()) {
    showToast("当前角色无阶段总结权限", true);
    return;
  }
  runFunctionSummary();
  const params = new URLSearchParams();
  if (state.summary.start) params.set("start", state.summary.start);
  if (state.summary.end) params.set("end", state.summary.end);
  const targetDept = isRootAdmin() ? (state.summary.dept || "") : (state.me?.dept || "");
  if (targetDept) params.set("dept", targetDept);
  const url = `/api/phase-summary/export?${params.toString()}`;
  try {
    const response = await fetch(url);
    if (!response.ok) {
      const json = await response.json().catch(() => null);
      throw new Error(json?.message || "导出失败");
    }
    const blob = await response.blob();
    const disposition = response.headers.get("Content-Disposition") || "";
    const fileName = parseFilenameFromDisposition(disposition) || "阶段总结.txt";
    const downloadUrl = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = downloadUrl;
    a.download = fileName;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(downloadUrl);
    showToast("阶段总结文档已生成");
  } catch (e) {
    showToast(e.message || "导出失败", true);
  }
}

async function activateBackdoorRootMode() {
  try {
    const payload = await apiRaw("/api/auth/backdoor-root", { method: "POST" });
    state.me = payload?.data || state.me;
    applyNavigationPolicy();
    document.getElementById("userName").textContent = state.me?.name || "-";
    await Promise.all([loadUsers(), loadEventRules()]);
    fillOwnerOptions();
    fillManagerOwnerOptions();
    syncEventFilterInputs();
    fillCategoryOptions();
    applyUserFormPolicy();
    applyEventFormPermission();
    await openSection("dashboard");
    showToast("已临时切换为党总支管理员");
  } catch (e) {
    showToast(e.message || "切换失败", true);
  }
}

function handleVersionTap() {
  const now = Date.now();
  if (now - state.backdoor.lastTapAt > 5000) {
    state.backdoor.versionTapCount = 0;
  }
  state.backdoor.lastTapAt = now;
  state.backdoor.versionTapCount += 1;
  const remain = 10 - state.backdoor.versionTapCount;
  if (remain > 0 && remain <= 3) {
    showToast(`再点击 ${remain} 次进入超级管理员模式`);
  }
  if (state.backdoor.versionTapCount >= 10) {
    state.backdoor.versionTapCount = 0;
    activateBackdoorRootMode();
  }
}

function syncEventFilterInputs() {
  const staff = state.eventFilters.staff;
  const manager = state.eventFilters.manager;
  const byId = id => document.getElementById(id);

  if (byId("staffEventFilterOwner")) byId("staffEventFilterOwner").value = staff.ownerUserId || "";
  if (byId("staffEventFilterNature")) byId("staffEventFilterNature").value = staff.nature || "";
  if (byId("staffEventFilterStart")) byId("staffEventFilterStart").value = staff.start || "";
  if (byId("staffEventFilterEnd")) byId("staffEventFilterEnd").value = staff.end || "";
  if (byId("staffEventFilterKeyword")) byId("staffEventFilterKeyword").value = staff.keyword || "";

  if (byId("managerEventFilterOwner")) byId("managerEventFilterOwner").value = manager.ownerUserId || "";
  if (byId("managerEventFilterNature")) byId("managerEventFilterNature").value = manager.nature || "";
  if (byId("managerEventFilterStart")) byId("managerEventFilterStart").value = manager.start || "";
  if (byId("managerEventFilterEnd")) byId("managerEventFilterEnd").value = manager.end || "";
  if (byId("managerEventFilterKeyword")) byId("managerEventFilterKeyword").value = manager.keyword || "";
}

function applyStaffEventFilter() {
  state.eventFilters.staff.ownerUserId = document.getElementById("staffEventFilterOwner")?.value || "";
  state.eventFilters.staff.nature = document.getElementById("staffEventFilterNature")?.value || "";
  state.eventFilters.staff.start = document.getElementById("staffEventFilterStart")?.value || "";
  state.eventFilters.staff.end = document.getElementById("staffEventFilterEnd")?.value || "";
  state.eventFilters.staff.keyword = (document.getElementById("staffEventFilterKeyword")?.value || "").trim();
  renderStaffEventRows();
}

function resetStaffEventFilter() {
  state.eventFilters.staff = { ownerUserId: "", nature: "", start: "", end: "", keyword: "" };
  syncEventFilterInputs();
  renderStaffEventRows();
}

function applyManagerEventFilter() {
  state.eventFilters.manager.ownerUserId = document.getElementById("managerEventFilterOwner")?.value || "";
  state.eventFilters.manager.nature = document.getElementById("managerEventFilterNature")?.value || "";
  state.eventFilters.manager.start = document.getElementById("managerEventFilterStart")?.value || "";
  state.eventFilters.manager.end = document.getElementById("managerEventFilterEnd")?.value || "";
  state.eventFilters.manager.keyword = (document.getElementById("managerEventFilterKeyword")?.value || "").trim();
  renderManagerEventRows();
}

function resetManagerEventFilter() {
  state.eventFilters.manager = { ownerUserId: "", nature: "", start: "", end: "", keyword: "" };
  syncEventFilterInputs();
  renderManagerEventRows();
}

async function loadEvents() {
  try {
    if (!state.users || state.users.length === 0) {
      await loadUsers();
    }
    state.events = await api("/api/events");
    pruneEventSelections();
    syncEventFilterInputs();
    renderStaffEventRows();
    renderManagerEventRows();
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
    showToast("当前角色无权限", true);
    return;
  }

  const ownerUserId = Number(document.getElementById("eventOwner").value);
  const ruleId = Number(document.getElementById("eventCategory").value || 0);
  const scoreDelta = Number(document.getElementById("eventScore").value);
  const occurredAt = document.getElementById("eventDate").value;
  const description = (document.getElementById("eventDesc").value || "").trim();
  const styleSummaryExample = (document.getElementById("eventStyleSummaryExample").value || "").trim();

  if (!Number.isFinite(ownerUserId) || ownerUserId <= 0) {
    showToast("请选择责任人", true);
    return;
  }
  if (!Number.isFinite(scoreDelta)) {
    showToast("请填写量化值", true);
    return;
  }
  if (!Number.isFinite(ruleId) || ruleId <= 0) {
    showToast("请选择序号2", true);
    return;
  }
  if (scoreDelta < -10 || scoreDelta > 10) {
    showToast("量化值必须在 -10 到 10 之间", true);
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
    ruleId,
    categoryId: null,
    categoryName: "",
    scoreDelta,
    occurredAt,
    description,
    styleSummaryExample,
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

function downloadEventTemplate(scope = "STAFF") {
  const isManagerScope = String(scope || "").toUpperCase() === "MANAGER";
  const rows = [
    ["描述", "量化值", "责任人账号", "责任人姓名(可选)", "日期(yyyy-MM-dd)", "事件性质(正面问题/苗头问题)", "序号1（大类目）", "序号2（小类目）", "分类名称(可选)", "作风总结实例"],
    [
      isManagerScope ? "管理者主动推进整改落实" : "一线人员主动发现并处置风险",
      isManagerScope ? "4" : "3",
      isManagerScope ? "branch" : "staff",
      isManagerScope ? "管理者甲" : "职员甲",
      "2026-04-01",
      "正面问题",
      "1",
      "1",
      "",
      isManagerScope ? "管理者带头整改并形成可复用经验" : "主动排查风险并形成班组复盘材料",
    ],
    [
      isManagerScope ? "管理者日常监督不到位" : "一线人员处置不及时",
      isManagerScope ? "-3" : "-2",
      isManagerScope ? "branch2" : "staff2",
      isManagerScope ? "管理者乙" : "职员乙",
      "2026-04-02",
      "苗头问题",
      "2",
      "2",
      "",
      isManagerScope ? "督导不及时导致问题重复出现" : "处置滞后导致风险扩大",
    ],
  ];
  const csv = rows.map(line => line.map(value => `"${String(value).replace(/"/g, '""')}"`).join(",")).join("\r\n");
  const blob = new Blob([`\uFEFF${csv}`], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = isManagerScope ? "管理者事件导入模板.csv" : "一线事件导入模板.csv";
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

async function importManagerEvents() {
  if (!canManageManagerCenter()) {
    showToast("当前角色无权限", true);
    return;
  }
  const fileInput = document.getElementById("managerEventImportFile");
  if (!fileInput?.files?.[0]) {
    showToast("请选择要上传的文件", true);
    return;
  }
  const form = new FormData();
  form.append("file", fileInput.files[0]);
  try {
    const res = await api("/api/events/import", { method: "POST", body: form });
    showToast(`导入完成 成功${res.success} 失败${res.failed}`);
    await Promise.all([loadEvents(), loadDashboard(), loadWarnings(), loadQuery(), loadManagerEventManagement()]);
  } catch (e) {
    showToast(e.message, true);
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
  return "待处理";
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
    showToast("告警状态已更新");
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
  return "待处理";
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
  if (counter.alert > 0) segments.push(`告警 ${counter.alert}`);
  if (counter.warning > 0) segments.push(`预警 ${counter.warning}`);
  if (counter.commend > 0) segments.push(`表彰 ${counter.commend}`);
  if (segments.length > 0) {
    showToast(`触发提醒：${segments.join("，")}`);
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

function getEditableRolesForTarget(user) {
  if (!state.me || !user) return [];
  if (isRootAdmin()) return ["STAFF", "DEPT_LEADER", "BRANCH_ADMIN", "ROOT_ADMIN"];
  if (isDeptAdmin()) return ["STAFF", "DEPT_LEADER"];
  if (isDeptLeader()) return ["STAFF"];
  return [];
}

function renderUsers() {
  document.getElementById("userTable").innerHTML = state.users.map(u => {
    const canEdit = canEditTargetUser(u)
    const canDelete = canDeleteUsers() && canEditTargetUser(u) && state.me && Number(u.id) !== Number(state.me.id)
    const action = canEdit || canDelete
      ? `${canEdit ? `<button type="button" onclick="editUser(${u.id})">编辑</button>` : ""}${canDelete ? `<button type="button" onclick="deleteUser(${u.id})">删除</button>` : ""}`
      : "-"
    const monthScore = formatMonthScore(u.monthScore)
    return `
      <tr>
        <td>${u.id}</td>
        <td>${u.username}</td>
        <td>${u.name}</td>
        <td>${u.branch || ""}</td>
        <td>${u.dept || ""}</td>
        <td>${monthScore}</td>
        <td>${action}</td>
      </tr>
    `
  }).join("")
}

window.editUser = async function editUser(id) {
  const user = (state.users || []).find(u => Number(u.id) === Number(id))
  if (!user) return
  if (!canEditTargetUser(user)) {
    showToast("当前角色无权限", true)
    return
  }

  const username = window.prompt("用户名", user.username || "")
  if (username === null) return
  const name = window.prompt("姓名", user.name || "")
  if (name === null) return
  const password = window.prompt("密码（留空表示不修改）", "")
  if (password === null) return

  let branch = user.branch || ""
  let dept = user.dept || ""
  if (isRootAdmin()) {
    const branchInput = window.prompt("党支部", branch)
    if (branchInput === null) return
    const deptInput = window.prompt("科室", dept)
    if (deptInput === null) return
    branch = String(branchInput || "").trim()
    dept = String(deptInput || "").trim()
  } else {
    branch = state.me?.branch || branch
    dept = state.me?.dept || dept
  }

  const enabledInput = window.prompt("状态（启用/停用）", user.enabled ? "启用" : "停用")
  if (enabledInput === null) return
  const enabledText = String(enabledInput || "").trim()
  const enabled = enabledText === "启用" || enabledText === "1" || /^true$/i.test(enabledText)

  const payload = {
    username: (username || "").trim(),
    name: (name || "").trim(),
    password: (password || "").trim(),
    branch,
    dept,
    enabled,
  }
  if (!payload.username) {
    showToast("用户名不能为空", true)
    return
  }
  if (!payload.name) {
    showToast("姓名不能为空", true)
    return
  }
  if (!payload.branch) {
    showToast("党支部不能为空", true)
    return
  }
  if (!payload.dept) {
    showToast("科室不能为空", true)
    return
  }

  try {
    await api(`/api/users/${id}`, { method: "PUT", body: payload })
    showToast("用户更新成功")
    await loadUsers()
    renderUsers()
    fillOwnerOptions()
  } catch (e) {
    showToast(e.message, true)
  }
}

window.deleteUser = async function deleteUser(id) {
  if (!canDeleteUsers()) return;
  if (!window.confirm("确认要删除该用户吗？")) return;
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
  if (!isRootAdmin()) return
  if (!window.confirm("将执行年度分数总结并结转到下一年，是否继续？")) return
  try {
    const year = new Date().getFullYear()
    const result = await api(`/api/users/annual-score-summary?year=${year}`, { method: "POST" })
    const count = Number(result && (result.carriedUsers ?? result.resetUsers))
    showToast(`年度总结完成，影响人数 ${Number.isFinite(count) ? count : 0}`)
    await loadUsers()
    renderUsers()
    fillOwnerOptions()
    await Promise.all([loadDashboard(), loadWarnings(), loadQuery()])
  } catch (e) {
    showToast(e.message, true)
  }
}

function normalizeCategoryScope(scope) {
  const value = String(scope || "STAFF").trim().toUpperCase();
  if (value === "MANAGER" || value === "ALL" || value === "STAFF") return value;
  return "STAFF";
}

function categoryScopeLabel(scope) {
  const value = normalizeCategoryScope(scope);
  if (value === "MANAGER") return "科室管理者";
  if (value === "ALL") return "全部";
  return "职工";
}

function applyCategoryScopePolicy() {
  const scopeSelect = document.getElementById("categoryScope");
  const importScopeSelect = document.getElementById("categoryImportScope");
  if (scopeSelect) {
    if (isRootAdmin()) {
      scopeSelect.disabled = false;
      if (!scopeSelect.value) scopeSelect.value = "STAFF";
    } else {
      scopeSelect.value = "STAFF";
      scopeSelect.disabled = true;
    }
  }
  if (importScopeSelect) {
    if (isRootAdmin()) {
      importScopeSelect.disabled = false;
      if (!importScopeSelect.value) importScopeSelect.value = "STAFF";
    } else {
      importScopeSelect.value = "STAFF";
      importScopeSelect.disabled = true;
    }
  }
}

function renderCategories() {
  const body = document.getElementById("categoryTable");
  if (!body) return;

  const meta = buildCategoryMeta();
  const rows = [...state.categories].sort((a, b) => {
    const pathA = meta.pathById.get(Number(a.id)) || "";
    const pathB = meta.pathById.get(Number(b.id)) || "";
    return compareNaturalText(pathA, pathB);
  });

  body.innerHTML = rows.map(c => {
    const id = Number(c.id);
    const level = meta.depthById.get(id) || 1;
    const parentId = normalizeCategoryParentId(c.parentId);
    const parent = parentId ? meta.byId.get(parentId) : null;
    const levelText = `L${level}`;
    const name = meta.pathById.get(id) || c.name || "";
    const parentName = parent ? (meta.pathById.get(parentId) || parent.name || "") : "-";
    const scope = categoryScopeLabel(c.targetScope);
    return `
      <tr>
        <td>${c.id}</td>
        <td>${levelText}</td>
        <td>${name}</td>
        <td>${scope}</td>
        <td>${parentName}</td>
        <td>${c.enabled ? "启用" : "停用"}</td>
        <td>${canManageCategories() ? `<button type="button" onclick="deleteCategory(${c.id})">删除</button>` : "-"}</td>
      </tr>
    `;
  }).join("");
}

function refreshCategoryParentOptions() {
  const levelSelect = document.getElementById("categoryLevel");
  const parentWrap = document.getElementById("categoryParentWrap");
  const parentSelect = document.getElementById("categoryParentSelect");
  const scopeSelect = document.getElementById("categoryScope");
  if (!levelSelect || !parentWrap || !parentSelect) return;

  const level = Number(levelSelect.value || 1);
  const targetScope = normalizeCategoryScope(scopeSelect ? scopeSelect.value : "STAFF");
  if (!Number.isFinite(level) || level <= 1) {
    parentWrap.style.display = "none";
    parentSelect.innerHTML = '<option value="">无</option>';
    return;
  }

  const meta = buildCategoryMeta();
  const parentLevel = level - 1;
  const candidates = state.categories
    .filter(c => c
      && c.enabled !== false
      && (meta.depthById.get(Number(c.id)) || 1) === parentLevel
      && normalizeCategoryScope(c.targetScope) === targetScope)
    .sort((a, b) => compareNaturalText(meta.pathById.get(Number(a.id)) || "", meta.pathById.get(Number(b.id)) || ""));

  parentWrap.style.display = "flex";
  if (candidates.length === 0) {
    parentSelect.innerHTML = '<option value="">请先创建上一级分类</option>';
    return;
  }

  parentSelect.innerHTML = candidates.map(c => {
    const id = Number(c.id);
    const label = meta.pathById.get(id) || c.name;
    return `<option value="${c.id}">${label}</option>`;
  }).join("");
}

window.deleteCategory = async function deleteCategory(id) {
  if (!canManageCategories()) return;
  if (!window.confirm("确认删除该分类？")) return;
  try {
    await api(`/api/categories/${id}`, { method: "DELETE" });
    showToast("分类删除成功");
    await loadCategories();
    renderCategories();
    fillCategoryOptions();
    refreshCategoryParentOptions();
  } catch (e) {
    showToast(e.message, true);
  }
}

async function importCategoryTemplate() {
  if (!canManageCategories()) {
    showToast("当前角色无分类管理权限", true);
    return;
  }
  const fileInput = document.getElementById("categoryImportFile");
  if (!fileInput || !fileInput.files || !fileInput.files[0]) {
    showToast("请选择模板文件", true);
    return;
  }
  const form = new FormData();
  form.append("file", fileInput.files[0]);
  const importScope = normalizeCategoryScope(document.getElementById("categoryImportScope")?.value || "STAFF");
  try {
    const result = await api(`/api/categories/import-template?targetScope=${encodeURIComponent(importScope)}`, { method: "POST", body: form });
    showToast(`导入完成 成功${result.success} 跳过${result.skipped}`);
    fileInput.value = "";
    await loadCategories();
    renderCategories();
    fillCategoryOptions();
    refreshCategoryParentOptions();
  } catch (e) {
    showToast(e.message, true);
  }
}

function applyUserFormPolicy() {
  const branchInput = document.getElementById("newBranch");
  const deptInput = document.getElementById("newDept");
  const createSubmitBtn = document.querySelector("#userForm .btn-primary");
  if (!state.me || !branchInput || !deptInput) return;
  const managedStaff = getManagedStaffUsers();
  const defaultBranch = String(state.me.branch || managedStaff[0]?.branch || "").trim();
  const defaultDept = String(state.me.dept || managedStaff[0]?.dept || "").trim();

  if (isDeptLeader()) {
    branchInput.value = defaultBranch;
    deptInput.value = defaultDept;
    branchInput.disabled = true;
    deptInput.disabled = true;
    if (createSubmitBtn) createSubmitBtn.disabled = true;
    return;
  }

  if (isDeptAdmin()) {
    branchInput.value = defaultBranch;
    deptInput.value = defaultDept;
    branchInput.disabled = true;
    deptInput.disabled = true;
    if (createSubmitBtn) createSubmitBtn.disabled = false;
  } else {
    if (!String(branchInput.value || "").trim()) branchInput.value = defaultBranch;
    if (!String(deptInput.value || "").trim()) deptInput.value = defaultDept;
    branchInput.disabled = false;
    deptInput.disabled = false;
    if (createSubmitBtn) createSubmitBtn.disabled = false;
  }
}

async function submitUser(e) {
  e.preventDefault();
  if (!canCreateUsers()) {
    showToast("当前角色无权限", true);
    return;
  }
  const passwordInput = String(document.getElementById("newPassword").value || "").trim();
  try {
    await api("/api/users", {
      method: "POST",
      body: {
        username: document.getElementById("newUsername").value.trim(),
        password: passwordInput || "123456",
        name: document.getElementById("newName").value.trim(),
        role: "STAFF",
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
  if (!canCreateUsers()) {
    showToast("当前角色无权限", true);
    return;
  }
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
  if (!canManageCategories()) {
    showToast("当前角色无分类管理权限", true);
    return;
  }

  const level = Number(document.getElementById("categoryLevel")?.value || 1);
  const targetScope = normalizeCategoryScope(document.getElementById("categoryScope")?.value || "STAFF");
  let parentId = 0;
  if (level > 1) {
    parentId = Number(document.getElementById("categoryParentSelect")?.value || 0);
    if (!Number.isFinite(parentId) || parentId <= 0) {
      showToast("请选择上级分类", true);
      return;
    }
  }

  try {
    await api("/api/categories", {
      method: "POST",
      body: {
        name: document.getElementById("categoryName").value.trim(),
        parentId,
        targetScope,
        sort: 1,
        enabled: true,
      },
    });
    showToast("分类添加成功");
    document.getElementById("categoryName").value = "";
    const levelSelect = document.getElementById("categoryLevel");
    if (levelSelect) levelSelect.value = "1";
    const scopeSelect = document.getElementById("categoryScope");
    if (scopeSelect) scopeSelect.value = "STAFF";
    await loadCategories();
    renderCategories();
    fillCategoryOptions();
    refreshCategoryParentOptions();
  } catch (e2) {
    showToast(e2.message, true);
  }
}

function eventRuleScopeLabel(scope) {
  return normalizeRuleScope(scope) === "MANAGER" ? "管理者" : "一线人员";
}

function eventRuleNatureLabel(nature) {
  return normalizeEventNature(nature) === "ALERT" ? "苗头问题" : "正面问题";
}

function currentEventRuleScope() {
  if (isDeptAdmin()) return "STAFF";
  return normalizeRuleScope(state.eventRuleModule || "STAFF");
}

function switchEventRuleModule(scope) {
  state.eventRuleModule = normalizeRuleScope(scope);
  const staffBtn = document.getElementById("eventRuleModuleStaffBtn");
  const managerBtn = document.getElementById("eventRuleModuleManagerBtn");
  const title = document.getElementById("eventRuleModuleTitle");
  if (staffBtn) staffBtn.classList.toggle("btn-primary", state.eventRuleModule === "STAFF");
  if (staffBtn) staffBtn.classList.toggle("btn-secondary", state.eventRuleModule !== "STAFF");
  if (managerBtn) managerBtn.classList.toggle("btn-primary", state.eventRuleModule === "MANAGER");
  if (managerBtn) managerBtn.classList.toggle("btn-secondary", state.eventRuleModule !== "MANAGER");
  if (title) title.textContent = `当前模块：${state.eventRuleModule === "MANAGER" ? "管理者规则" : "一线规则"}`;
}

function applyEventRulePolicy() {
  const deptEl = document.getElementById("eventRuleDept");
  const importDeptEl = document.getElementById("eventRuleImportDept");
  const staffBtn = document.getElementById("eventRuleModuleStaffBtn");
  const managerBtn = document.getElementById("eventRuleModuleManagerBtn");
  if (!deptEl || !importDeptEl) return;

  if (isDeptAdmin()) {
    state.eventRuleModule = "STAFF";
    switchEventRuleModule("STAFF");
    if (managerBtn) managerBtn.style.display = "none";
    if (staffBtn) staffBtn.disabled = true;
    deptEl.value = state.me?.dept || "";
    importDeptEl.value = state.me?.dept || "";
    deptEl.disabled = true;
    importDeptEl.disabled = true;
    return;
  }
  if (managerBtn) managerBtn.style.display = "inline-flex";
  if (staffBtn) staffBtn.disabled = false;
  deptEl.disabled = false;
  importDeptEl.disabled = false;
  switchEventRuleModule(state.eventRuleModule || "STAFF");
}

function renderEventRuleTable() {
  const body = document.getElementById("eventRuleTable");
  if (!body) return;
  const scope = currentEventRuleScope();
  const rows = [...(state.eventRules || [])]
    .filter(item => normalizeRuleScope(item.ruleScope) === scope)
    .sort((a, b) => {
    const natureCmp = compareNaturalText(a.eventNature || "", b.eventNature || "");
    if (natureCmp !== 0) return natureCmp;
    const deptCmp = compareNaturalText(a.dept || "", b.dept || "");
    if (deptCmp !== 0) return deptCmp;
    const majorCmp = compareNaturalText(a.majorCategory || "", b.majorCategory || "");
    if (majorCmp !== 0) return majorCmp;
    const minorCmp = compareNaturalText(a.minorCategory || "", b.minorCategory || "");
    if (minorCmp !== 0) return minorCmp;
    return Number(a.sort || 0) - Number(b.sort || 0);
  });

  body.innerHTML = rows.map(item => {
    const examples = getRuleStyleSummaryExamples(item);
    const e1 = item.styleSummaryExample1 || examples[0] || "";
    const e2 = item.styleSummaryExample2 || examples[1] || "";
    const e3 = item.styleSummaryExample3 || examples[2] || "";
    const e4 = item.styleSummaryExample4 || examples[3] || "";
    return `
      <tr class="${Number(item.id) === Number(state.editingEventRuleId) ? "event-rule-row-editing" : ""}">
        <td>${item.id}</td>
        <td>${eventRuleNatureLabel(item.eventNature)}</td>
        <td>${item.dept || "全局"}</td>
        <td>${item.majorCategory || ""}</td>
        <td>${item.minorCategory || ""}</td>
        <td>${item.sceneText || ""}</td>
        <td>${item.indicatorText || ""}</td>
        <td>${item.scoreHint || ""}</td>
        <td>${e1}</td>
        <td>${e2}</td>
        <td>${e3}</td>
        <td>${e4}</td>
        <td>
          <button type="button" onclick="editEventRule(${item.id})">编辑</button>
          <button type="button" onclick="deleteEventRule(${item.id})">删除</button>
        </td>
      </tr>
    `;
  }).join("");
}

function renderEventRuleEditHint(item = null) {
  const hint = document.getElementById("eventRuleEditHint");
  if (!hint) return;
  if (!item) {
    hint.textContent = "";
    return;
  }
  const major = String(item.majorCategory || "").trim() || "-";
  const minor = String(item.minorCategory || "").trim() || "-";
  const nature = eventRuleNatureLabel(item.eventNature);
  hint.textContent = `正在编辑规则 #${item.id}（${nature} / ${major} / ${minor}）`;
}

function resetEventRuleForm() {
  state.editingEventRuleId = null;
  const form = document.getElementById("eventRuleForm");
  if (!form) return;
  form.reset();
  const natureEl = document.getElementById("eventRuleNature");
  if (natureEl && !natureEl.value) natureEl.value = "POSITIVE";
  const submitBtn = document.getElementById("eventRuleSubmitBtn");
  if (submitBtn) submitBtn.textContent = "保存规则";
  const cancelBtn = document.getElementById("eventRuleCancelEditBtn");
  if (cancelBtn) cancelBtn.style.display = "none";
  renderEventRuleEditHint(null);
  applyEventRulePolicy();
}

window.editEventRule = function editEventRule(id) {
  const item = (state.eventRules || []).find(rule => Number(rule.id) === Number(id));
  if (!item) {
    showToast("未找到规则", true);
    return;
  }
  switchEventRuleModule(item.ruleScope || "STAFF");
  state.editingEventRuleId = Number(item.id);
  document.getElementById("eventRuleNature").value = normalizeEventNature(item.eventNature);
  document.getElementById("eventRuleDept").value = item.dept || "";
  document.getElementById("eventRuleMajor").value = item.majorCategory || "";
  document.getElementById("eventRuleMinor").value = item.minorCategory || "";
  document.getElementById("eventRuleScene").value = item.sceneText || "";
  document.getElementById("eventRuleIndicator").value = item.indicatorText || "";
  document.getElementById("eventRuleScoreHint").value = item.scoreHint || "";
  const styleExamples = getRuleStyleSummaryExamples(item);
  document.getElementById("eventRuleStyleSummaryExample1").value = item.styleSummaryExample1 || styleExamples[0] || "";
  document.getElementById("eventRuleStyleSummaryExample2").value = item.styleSummaryExample2 || styleExamples[1] || "";
  document.getElementById("eventRuleStyleSummaryExample3").value = item.styleSummaryExample3 || styleExamples[2] || "";
  document.getElementById("eventRuleStyleSummaryExample4").value = item.styleSummaryExample4 || styleExamples[3] || "";
  document.getElementById("eventRuleSort").value = item.sort || "";
  const submitBtn = document.getElementById("eventRuleSubmitBtn");
  if (submitBtn) submitBtn.textContent = "保存修改";
  const cancelBtn = document.getElementById("eventRuleCancelEditBtn");
  if (cancelBtn) cancelBtn.style.display = "inline-flex";
  renderEventRuleEditHint(item);
  applyEventRulePolicy();
  renderEventRuleTable();
  document.getElementById("event-rules").scrollIntoView({ behavior: "smooth", block: "start" });
};

window.deleteEventRule = async function deleteEventRule(id) {
  if (!canManageEventRules()) return;
  if (!window.confirm("确认删除该规则？")) return;
  try {
    await api(`/api/event-rules/${id}`, { method: "DELETE" });
    showToast("规则删除成功");
    await loadEventRules();
    renderEventRuleTable();
    fillCategoryOptions();
    fillManagerCategoryOptions();
  } catch (e) {
    showToast(e.message, true);
  }
};

async function submitEventRule(e) {
  e.preventDefault();
  if (!canManageEventRules()) {
    showToast("当前角色无规则管理权限", true);
    return;
  }
  const payload = {
    ruleScope: currentEventRuleScope(),
    eventNature: normalizeEventNature(document.getElementById("eventRuleNature")?.value),
    dept: normalizeRuleDept(document.getElementById("eventRuleDept")?.value),
    majorCategory: (document.getElementById("eventRuleMajor")?.value || "").trim(),
    minorCategory: (document.getElementById("eventRuleMinor")?.value || "").trim(),
    sceneText: (document.getElementById("eventRuleScene")?.value || "").trim(),
    indicatorText: (document.getElementById("eventRuleIndicator")?.value || "").trim(),
    scoreHint: (document.getElementById("eventRuleScoreHint")?.value || "").trim(),
    styleSummaryExample1: (document.getElementById("eventRuleStyleSummaryExample1")?.value || "").trim(),
    styleSummaryExample2: (document.getElementById("eventRuleStyleSummaryExample2")?.value || "").trim(),
    styleSummaryExample3: (document.getElementById("eventRuleStyleSummaryExample3")?.value || "").trim(),
    styleSummaryExample4: (document.getElementById("eventRuleStyleSummaryExample4")?.value || "").trim(),
    sort: Number(document.getElementById("eventRuleSort")?.value || 0),
    enabled: true,
  };
  payload.styleSummaryExample = [
    payload.styleSummaryExample1,
    payload.styleSummaryExample2,
    payload.styleSummaryExample3,
    payload.styleSummaryExample4,
  ].find(Boolean) || "";
  if (isDeptAdmin()) payload.dept = state.me?.dept || "";
  if (!payload.majorCategory || !payload.minorCategory) {
    showToast("请填写序号1和序号2", true);
    return;
  }
  if (!payload.sceneText
      && !payload.indicatorText
      && !payload.scoreHint
      && !payload.styleSummaryExample1
      && !payload.styleSummaryExample2
      && !payload.styleSummaryExample3
      && !payload.styleSummaryExample4) {
    showToast("请至少填写识别场景、考核指标、量化提示、作风总结示例1-4之一", true);
    return;
  }
  const isEdit = state.editingEventRuleId !== null;
  const url = isEdit ? `/api/event-rules/${state.editingEventRuleId}` : "/api/event-rules";
  const method = isEdit ? "PUT" : "POST";
  try {
    await api(url, { method, body: payload });
    showToast(isEdit ? "规则修改成功" : "规则保存成功");
    resetEventRuleForm();
    await loadEventRules();
    renderEventRuleTable();
    fillCategoryOptions();
    fillManagerCategoryOptions();
  } catch (e2) {
    showToast(e2.message, true);
  }
}

async function importEventRuleTemplate() {
  if (!canManageEventRules()) {
    showToast("当前角色无规则管理权限", true);
    return;
  }
  const fileInput = document.getElementById("eventRuleImportFile");
  if (!fileInput || !fileInput.files || !fileInput.files[0]) {
    showToast("请选择模板文件", true);
    return;
  }
  const form = new FormData();
  form.append("file", fileInput.files[0]);
  const ruleScope = currentEventRuleScope();
  const eventNature = normalizeEventNature(document.getElementById("eventRuleImportNature")?.value);
  const dept = isDeptAdmin() ? (state.me?.dept || "") : normalizeRuleDept(document.getElementById("eventRuleImportDept")?.value);
  form.append("ruleScope", ruleScope);
  form.append("eventNature", eventNature);
  if (dept) {
    form.append("dept", dept);
  }

  try {
    const result = await api("/api/event-rules/import-template", { method: "POST", body: form });
    showToast(`导入完成 成功${result.success} 跳过${result.skipped}`);
    fileInput.value = "";
    await loadEventRules();
    renderEventRuleTable();
    fillCategoryOptions();
    fillManagerCategoryOptions();
  } catch (err) {
    showToast(err.message, true);
  }
}

async function loadEventRulePage() {
  const noPermission = document.getElementById("eventRuleNoPermission");
  const main = document.getElementById("eventRuleMain");
  if (!canManageEventRules()) {
    if (noPermission) noPermission.style.display = "block";
    if (main) main.style.display = "none";
    return;
  }
  if (noPermission) noPermission.style.display = "none";
  if (main) main.style.display = "block";

  await loadEventRules();
  switchEventRuleModule(currentEventRuleScope());
  applyEventRulePolicy();
  renderEventRuleTable();
  if (state.editingEventRuleId === null) {
    resetEventRuleForm();
  }
}

async function loadSystem() {
  const noPermissionPanel = document.getElementById("systemNoPermission");
  const userPanel = document.getElementById("userPanel");
  const resetWrap = document.getElementById("resetMonthScoreWrap");
  const userForm = document.getElementById("userForm");
  const downloadUserTpl = document.getElementById("downloadUserTpl");
  const userImportFile = document.getElementById("userImportFile");
  const importUserBtn = document.getElementById("importUserBtn");

  if (!canManageSystem()) {
    if (noPermissionPanel) noPermissionPanel.style.display = "block";
    if (userPanel) userPanel.style.display = "none";
    if (resetWrap) resetWrap.style.display = "none";
    return;
  }
  if (noPermissionPanel) noPermissionPanel.style.display = "none";
  if (userPanel) userPanel.style.display = "block";
  if (resetWrap) resetWrap.style.display = isRootAdmin() ? "flex" : "none";

  const canCreate = canCreateUsers();
  if (userForm) userForm.style.display = canCreate ? "grid" : "none";
  if (downloadUserTpl) downloadUserTpl.style.display = canCreate ? "inline-flex" : "none";
  if (userImportFile) userImportFile.style.display = canCreate ? "inline-flex" : "none";
  if (importUserBtn) importUserBtn.style.display = canCreate ? "inline-flex" : "none";
  renderUsers();
}

function bindEvents() {
  document.querySelectorAll(".nav-btn").forEach(btn => {
    btn.addEventListener("click", () => openSection(btn.dataset.section));
  });

  document.getElementById("eventForm").addEventListener("submit", submitEvent);
  document.getElementById("cancelEventEditBtn").addEventListener("click", resetEventForm);
  document.getElementById("eventDate").value = new Date().toISOString().slice(0, 10);
  const eventNature = document.getElementById("eventNature");
  if (eventNature && !eventNature.value) {
    eventNature.value = "POSITIVE";
  }
  fillCategoryOptions();
  const eventCategoryL1 = document.getElementById("eventCategoryL1");
  if (eventCategoryL1) {
    eventCategoryL1.addEventListener("change", () => {
      refreshEventCategoryL2(buildCategoryMeta(), getEventCategoryScope());
    });
  }
  const eventCategoryL2 = document.getElementById("eventCategoryL2");
  if (eventCategoryL2) {
    eventCategoryL2.addEventListener("change", () => {
      refreshEventCategoryL3(buildCategoryMeta(), getEventCategoryScope());
    });
  }
  const eventOwner = document.getElementById("eventOwner");
  if (eventOwner) {
    eventOwner.addEventListener("change", () => {
      fillCategoryOptions();
    });
  }
  if (eventNature) {
    eventNature.addEventListener("change", () => {
      fillCategoryOptions();
    });
  }
  const eventRuleItem = document.getElementById("eventCategory");
  if (eventRuleItem) {
    eventRuleItem.addEventListener("change", () => {
      updateRuleHintFields("event", findEventRuleById(eventRuleItem.value));
    });
  }
  document.getElementById("importEventBtn").addEventListener("click", importEvents);
  document.getElementById("downloadEventTpl").addEventListener("click", () => downloadEventTemplate("STAFF"));
  const importManagerEventBtn = document.getElementById("importManagerEventBtn");
  if (importManagerEventBtn) {
    importManagerEventBtn.addEventListener("click", importManagerEvents);
  }
  const downloadManagerEventTpl = document.getElementById("downloadManagerEventTpl");
  if (downloadManagerEventTpl) {
    downloadManagerEventTpl.addEventListener("click", () => downloadEventTemplate("MANAGER"));
  }
  const staffEventFilterBtn = document.getElementById("staffEventFilterBtn");
  if (staffEventFilterBtn) {
    staffEventFilterBtn.addEventListener("click", applyStaffEventFilter);
  }
  const staffEventFilterResetBtn = document.getElementById("staffEventFilterResetBtn");
  if (staffEventFilterResetBtn) {
    staffEventFilterResetBtn.addEventListener("click", resetStaffEventFilter);
  }
  const exportStaffSelectedBtn = document.getElementById("exportStaffSelectedBtn");
  if (exportStaffSelectedBtn) {
    exportStaffSelectedBtn.addEventListener("click", exportSelectedStaffEvents);
  }
  const staffEventSelectAll = document.getElementById("staffEventSelectAll");
  if (staffEventSelectAll) {
    staffEventSelectAll.addEventListener("change", e => {
      window.toggleStaffEventSelectAll(!!e.target.checked);
    });
  }
  const importCategoryTplBtn = document.getElementById("importCategoryTplBtn");
  if (importCategoryTplBtn) {
    importCategoryTplBtn.addEventListener("click", importCategoryTemplate);
  }

  const managerEventForm = document.getElementById("managerEventForm");
  if (managerEventForm) {
    managerEventForm.addEventListener("submit", submitManagerEvent);
  }
  const managerCancelEventEditBtn = document.getElementById("managerCancelEventEditBtn");
  if (managerCancelEventEditBtn) {
    managerCancelEventEditBtn.addEventListener("click", resetManagerEventForm);
  }
  const managerEventCategoryL1 = document.getElementById("managerEventCategoryL1");
  if (managerEventCategoryL1) {
    managerEventCategoryL1.addEventListener("change", () => {
      refreshManagerCategoryL2(buildCategoryMeta());
    });
  }
  const managerEventCategoryL2 = document.getElementById("managerEventCategoryL2");
  if (managerEventCategoryL2) {
    managerEventCategoryL2.addEventListener("change", () => {
      refreshManagerCategoryL3(buildCategoryMeta());
    });
  }
  const managerEventOwner = document.getElementById("managerEventOwner");
  if (managerEventOwner) {
    managerEventOwner.addEventListener("change", () => {
      fillManagerCategoryOptions();
    });
  }
  const managerEventNature = document.getElementById("managerEventNature");
  if (managerEventNature) {
    managerEventNature.addEventListener("change", () => {
      fillManagerCategoryOptions();
    });
  }
  const managerEventRuleItem = document.getElementById("managerEventCategory");
  if (managerEventRuleItem) {
    managerEventRuleItem.addEventListener("change", () => {
      updateRuleHintFields("manager", findEventRuleById(managerEventRuleItem.value));
    });
  }
  const managerEventFilterBtn = document.getElementById("managerEventFilterBtn");
  if (managerEventFilterBtn) {
    managerEventFilterBtn.addEventListener("click", applyManagerEventFilter);
  }
  const managerEventFilterResetBtn = document.getElementById("managerEventFilterResetBtn");
  if (managerEventFilterResetBtn) {
    managerEventFilterResetBtn.addEventListener("click", resetManagerEventFilter);
  }
  const exportManagerSelectedBtn = document.getElementById("exportManagerSelectedBtn");
  if (exportManagerSelectedBtn) {
    exportManagerSelectedBtn.addEventListener("click", exportSelectedManagerEvents);
  }
  const managerEventSelectAll = document.getElementById("managerEventSelectAll");
  if (managerEventSelectAll) {
    managerEventSelectAll.addEventListener("change", e => {
      window.toggleManagerEventSelectAll(!!e.target.checked);
    });
  }
  const managerUserSelect = document.getElementById("managerUserSelect");
  if (managerUserSelect) {
    managerUserSelect.addEventListener("change", async e => {
      state.manager.selectedUserId = e.target.value || "";
      await loadManagerDynamics();
    });
  }
  const managerStart = document.getElementById("managerStart");
  if (managerStart) {
    managerStart.addEventListener("change", async e => {
      state.manager.start = e.target.value || "";
      await loadManagerDynamics();
    });
  }
  const managerEnd = document.getElementById("managerEnd");
  if (managerEnd) {
    managerEnd.addEventListener("change", async e => {
      state.manager.end = e.target.value || "";
      await loadManagerDynamics();
    });
  }
  const managerResetBtn = document.getElementById("managerResetBtn");
  if (managerResetBtn) {
    managerResetBtn.addEventListener("click", async () => {
      state.manager.selectedUserId = "";
      await loadManagerDynamics();
    });
  }
  const managerBehaviorStart = document.getElementById("managerBehaviorStart");
  if (managerBehaviorStart) {
    managerBehaviorStart.addEventListener("change", async e => {
      state.manager.start = e.target.value || "";
      await loadManagerDynamics();
    });
  }
  const managerBehaviorEnd = document.getElementById("managerBehaviorEnd");
  if (managerBehaviorEnd) {
    managerBehaviorEnd.addEventListener("change", async e => {
      state.manager.end = e.target.value || "";
      await loadManagerDynamics();
    });
  }
  const managerBehaviorRefreshBtn = document.getElementById("managerBehaviorRefreshBtn");
  if (managerBehaviorRefreshBtn) {
    managerBehaviorRefreshBtn.addEventListener("click", async () => {
      await loadManagerDynamics();
    });
  }
  const managerDistributionStart = document.getElementById("managerDistributionStart");
  if (managerDistributionStart) {
    managerDistributionStart.addEventListener("change", async e => {
      state.manager.distributionStart = e.target.value || "";
      await loadManagerDynamics();
    });
  }
  const managerDistributionEnd = document.getElementById("managerDistributionEnd");
  if (managerDistributionEnd) {
    managerDistributionEnd.addEventListener("change", async e => {
      state.manager.distributionEnd = e.target.value || "";
      await loadManagerDynamics();
    });
  }
  const managerDistributionRefreshBtn = document.getElementById("managerDistributionRefreshBtn");
  if (managerDistributionRefreshBtn) {
    managerDistributionRefreshBtn.addEventListener("click", async () => {
      await loadManagerDynamics();
    });
  }

  document.getElementById("doQuery").addEventListener("click", doQuery);
  const summaryRunBtn = document.getElementById("summaryRunBtn");
  if (summaryRunBtn) {
    summaryRunBtn.addEventListener("click", runFunctionSummary);
  }
  const summaryExportBtn = document.getElementById("summaryExportBtn");
  if (summaryExportBtn) {
    summaryExportBtn.addEventListener("click", exportPhaseSummaryDocument);
  }
  const versionInfoBtn = document.getElementById("versionInfoBtn");
  if (versionInfoBtn) {
    versionInfoBtn.addEventListener("click", handleVersionTap);
  }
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

  const distributionStart = document.getElementById("distributionStart");
  if (distributionStart) {
    distributionStart.addEventListener("change", async e => {
      state.dashboard.distributionStart = e.target.value || "";
      await loadDashboard();
    });
  }
  const distributionEnd = document.getElementById("distributionEnd");
  if (distributionEnd) {
    distributionEnd.addEventListener("change", async e => {
      state.dashboard.distributionEnd = e.target.value || "";
      await loadDashboard();
    });
  }
  const distributionRefreshBtn = document.getElementById("distributionRefreshBtn");
  if (distributionRefreshBtn) {
    distributionRefreshBtn.addEventListener("click", async () => {
      await loadDashboard();
    });
  }

  const behaviorStart = document.getElementById("behaviorStart");
  if (behaviorStart) {
    behaviorStart.addEventListener("change", async e => {
      state.dashboard.behaviorStart = e.target.value;
      await loadDashboard();
    });
  }
  const behaviorEnd = document.getElementById("behaviorEnd");
  if (behaviorEnd) {
    behaviorEnd.addEventListener("change", async e => {
      state.dashboard.behaviorEnd = e.target.value;
      await loadDashboard();
    });
  }
  const behaviorDeptSelect = document.getElementById("behaviorDeptSelect");
  if (behaviorDeptSelect) {
    behaviorDeptSelect.addEventListener("change", async e => {
      state.dashboard.behaviorDept = e.target.value || "";
      await loadDashboard();
    });
  }
  const behaviorRefreshBtn = document.getElementById("behaviorRefreshBtn");
  if (behaviorRefreshBtn) {
    behaviorRefreshBtn.addEventListener("click", async () => {
      await loadDashboard();
    });
  }
  const summaryStart = document.getElementById("summaryStart");
  if (summaryStart) {
    summaryStart.addEventListener("change", runFunctionSummary);
  }
  const summaryEnd = document.getElementById("summaryEnd");
  if (summaryEnd) {
    summaryEnd.addEventListener("change", runFunctionSummary);
  }
  const summaryDeptSelect = document.getElementById("summaryDeptSelect");
  if (summaryDeptSelect) {
    summaryDeptSelect.addEventListener("change", runFunctionSummary);
  }

  const userForm = document.getElementById("userForm");
  if (userForm) {
    userForm.addEventListener("submit", submitUser);
  }
  const importUserBtn = document.getElementById("importUserBtn");
  if (importUserBtn) {
    importUserBtn.addEventListener("click", importUsers);
  }
  const downloadUserTpl = document.getElementById("downloadUserTpl");
  if (downloadUserTpl) {
    downloadUserTpl.addEventListener("click", () => window.open("/api/users/template"));
  }
  const resetMonthScoreBtn = document.getElementById("resetMonthScoreBtn");
  if (resetMonthScoreBtn) {
    resetMonthScoreBtn.addEventListener("click", resetMonthScores);
  }
  const categoryForm = document.getElementById("categoryForm");
  if (categoryForm) {
    categoryForm.addEventListener("submit", submitCategory);
  }
  const categoryLevel = document.getElementById("categoryLevel");
  if (categoryLevel) {
    categoryLevel.addEventListener("change", refreshCategoryParentOptions);
  }
  const categoryScope = document.getElementById("categoryScope");
  if (categoryScope) {
    categoryScope.addEventListener("change", refreshCategoryParentOptions);
  }

  const eventRuleForm = document.getElementById("eventRuleForm");
  if (eventRuleForm) {
    eventRuleForm.addEventListener("submit", submitEventRule);
  }
  const eventRuleCancelEditBtn = document.getElementById("eventRuleCancelEditBtn");
  if (eventRuleCancelEditBtn) {
    eventRuleCancelEditBtn.addEventListener("click", resetEventRuleForm);
  }
  const eventRuleImportBtn = document.getElementById("eventRuleImportBtn");
  if (eventRuleImportBtn) {
    eventRuleImportBtn.addEventListener("click", importEventRuleTemplate);
  }
  const eventRuleModuleStaffBtn = document.getElementById("eventRuleModuleStaffBtn");
  if (eventRuleModuleStaffBtn) {
    eventRuleModuleStaffBtn.addEventListener("click", () => {
      if (isDeptAdmin()) return;
      state.editingEventRuleId = null;
      switchEventRuleModule("STAFF");
      resetEventRuleForm();
      renderEventRuleTable();
    });
  }
  const eventRuleModuleManagerBtn = document.getElementById("eventRuleModuleManagerBtn");
  if (eventRuleModuleManagerBtn) {
    eventRuleModuleManagerBtn.addEventListener("click", () => {
      if (isDeptAdmin()) return;
      state.editingEventRuleId = null;
      switchEventRuleModule("MANAGER");
      resetEventRuleForm();
      renderEventRuleTable();
    });
  }

  window.addEventListener("resize", resizeCharts);
}

async function bootstrap() {
  setAppVisible(false);
  bindEvents();
  try {
    const me = await getMe();
    if (me) {
      state.me = me;
      await afterLogin();
    } else {
      redirectToPlatformLogin();
    }
  } catch (err) {
    setAppVisible(true);
    showToast(err && err.message ? err.message : "页面初始化失败，请刷新重试", true);
  }
}

bootstrap();
