# Zuo Style Quant System

## 1. Run in IntelliJ IDEA
1. Open project: `d:/Project/zuo`
2. Use JDK 17 for Project SDK
3. Choose mode in `src/main/resources/application.properties`:
   - `app.demo-mode=true` -> demo mode, no database required
   - `app.demo-mode=false` -> MySQL mode
4. If using MySQL mode, prepare MySQL 5.7 and run init script:
   - `mysql -uroot -p < zuo.sql`
5. Edit DB config in `src/main/resources/application.properties` if needed
6. Run main class: `com.zuo.ZuoApplication`
7. Open browser: `http://localhost:8080`

## 2. Default accounts
- `root / 123456` (ROOT_ADMIN)
- `branch / 123456` (BRANCH_ADMIN, 运行保障室)
- `branch2 / 123456` (BRANCH_ADMIN, 装备维护室)
- `staff / 123456` (STAFF, 运行保障室)
- `staff2 / 123456` (STAFF, 装备维护室)

## 3. What is persisted in MySQL
- users (`sys_user`)
- categories (`category`)
- events (`style_event`)
- feedback (`feedback`)
- warning status (`warning_status`)
- system settings (`system_setting`)

Captcha data is temporary and stored in memory only.

## 4. Excel template endpoints
- event template: `/api/events/template`
- user template: `/api/users/template`

## 5. Notes
- This version is built for MySQL 5.7.
- If DB connection fails, verify URL/user/password in `application.properties`.
- In demo mode, all business data is in memory and will reset after restart.
