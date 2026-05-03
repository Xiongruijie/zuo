# 平台权限与作风量化对接接口文档

更新时间：2026-04-29  
适用范围：`/api/platform/*`、`/api/platform/integration/style-quant/*`、`/api/auth/*`

## 1. 通用约定
- 基础地址：同域服务，如 `http://localhost:8080`
- 鉴权方式：`HttpSession`（Cookie）
- 统一返回：

```json
{
  "success": true,
  "message": "ok",
  "data": {}
}
```

## 2. 登录接口
- `GET /api/auth/captcha`
- `POST /api/auth/login`
- `GET /api/auth/me`
- `POST /api/auth/logout`

## 3. 角色管理主接口（平台权限中心）
以下接口用于“角色管理、组织管理、账号管理”页面，均要求 `ROOT_ADMIN`。

### 3.1 组织管理
- `GET /api/platform/org-units` 查询组织
- `POST /api/platform/org-units` 新增组织
- `PUT /api/platform/org-units/{id}` 修改组织
- `DELETE /api/platform/org-units/{id}` 删除组织

### 3.2 角色管理
- `GET /api/platform/role-attr-defs` 查询角色属性定义
- `GET /api/platform/roles` 查询角色（含属性、管理范围）
- `POST /api/platform/roles` 新增角色
- `PUT /api/platform/roles/{id}` 修改角色
- `DELETE /api/platform/roles/{id}` 删除角色

角色关键字段：
- `attributes.PERSONA_TYPE`：`MANAGER` / `STAFF`
- `scopes[].scopeType`：`ALL` / `SELF_ONLY` / `SELF_AND_DESC` / `CUSTOM`
- `scopes[].orgUnitId`：角色管理范围组织

### 3.3 账号管理
- `GET /api/platform/accounts` 查询账号
- `POST /api/platform/accounts` 新增账号
- `PUT /api/platform/accounts/{id}` 修改账号
- `DELETE /api/platform/accounts/{id}` 删除账号

账号关键字段：
- `manager`：是否管理者（作风量化归类优先字段）
- `tuanwei`：是否团委
- `tuangan`：是否团干
- `roleBindings[]`：账号绑定角色与组织

## 4. 平台到作风量化对接接口（新增）
以下接口用于“平台向作风量化系统提供组织/角色/账号及能力数据”，均要求 `ROOT_ADMIN`。

### 4.1 组织同步数据
- `GET /api/platform/integration/style-quant/org-units`

返回平台组织树（含层级与路径）。

### 4.2 角色同步与能力数据
- `GET /api/platform/integration/style-quant/roles`

返回字段包含：
- `personaType`：`MANAGER`/`STAFF`
- `canUseStyleQuant`：该角色是否可用于作风量化
- `canManageManagerQuant`：是否可管理“管理者作风量化”

### 4.3 账号同步与归类数据
- `GET /api/platform/integration/style-quant/accounts`

返回字段包含：
- `manager`：是否管理者（优先归类依据）
- `styleQuantSubject`：`MANAGER` / `STAFF`
- `canManageManagerQuant`：该账号是否可管理管理者作风
- `roleNames`：账号当前角色名列表

### 4.4 可管理职员名单
- `GET /api/platform/integration/style-quant/manageable-staff?managerUsername={username}`

返回该管理者按“角色管理范围 + 角色类型”可管理的职员账号列表。

## 5. 作风量化权限对接规则
系统已按以下规则生效：

1. 作风量化归类规则  
   先看平台账号 `manager` 字段；若未命中再按角色 `PERSONA_TYPE` 兜底。
   - `manager=true` -> 管理者作风
   - 否则 -> 一线作风

2. 管理者可管理职员规则  
   基于平台角色范围（`scopeType + orgUnitId`）与角色类型（`PERSONA_TYPE=MANAGER`）判定。
   仅可管理范围内“非管理者”账号。

3. 管理者作风量化管理权限规则  
   仅具备一级组织（党总支层级）管理范围的管理者角色可管理“管理者作风量化”。

4. 一线作风权限规则  
   科室书记仅可在其组织范围内管理职员事件与规则。

## 6. 角色与作风量化能力映射
- `PERSONA_TYPE=STAFF`：用于一线账号归类
- `PERSONA_TYPE=MANAGER`：用于管理者账号归类
- 角色可见/可管范围：由 `platform_role_scope` 决定
- 能否进入作风量化：角色需有 `ALL` 或 `STYLE_QUANT` 模块范围

## 7. 说明
- 作风量化原有业务流程不变，仅权限来源切换为平台组织/角色/账号数据。
- 旧 `sys_user` 仍保留为运行数据层，平台账号会同步到作风量化账号体系。
- “系统管理（旧账号管理入口）”已从作风量化导航移除，由平台“权限与角色管理”统一管理。
