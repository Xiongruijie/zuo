-- MySQL 5.7 init script for Zuo system
-- usage:
--   mysql -uroot -p < zuo.sql

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE DATABASE IF NOT EXISTS `zuo`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;
USE `zuo`;

DROP TABLE IF EXISTS `system_setting`;
DROP TABLE IF EXISTS `event_rule_staff_positive`;
DROP TABLE IF EXISTS `event_rule_staff_alert`;
DROP TABLE IF EXISTS `event_rule_manager_positive`;
DROP TABLE IF EXISTS `event_rule_manager_alert`;
DROP TABLE IF EXISTS `warning_status`;
DROP TABLE IF EXISTS `feedback`;
DROP TABLE IF EXISTS `style_event`;
DROP TABLE IF EXISTS `category`;
DROP TABLE IF EXISTS `platform_account_role`;
DROP TABLE IF EXISTS `platform_account`;
DROP TABLE IF EXISTS `platform_role_scope`;
DROP TABLE IF EXISTS `platform_role_attr_val`;
DROP TABLE IF EXISTS `platform_role_attr_def`;
DROP TABLE IF EXISTS `platform_role`;
DROP TABLE IF EXISTS `platform_org_unit`;
DROP TABLE IF EXISTS `sys_user`;

CREATE TABLE `sys_user` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `username` VARCHAR(64) NOT NULL,
  `password` VARCHAR(128) NOT NULL,
  `name` VARCHAR(64) NOT NULL,
  `role` VARCHAR(32) NOT NULL,
  `branch_name` VARCHAR(128) NOT NULL,
  `dept_name` VARCHAR(128) NOT NULL,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`),
  KEY `idx_sys_user_role` (`role`),
  KEY `idx_sys_user_branch` (`branch_name`),
  KEY `idx_sys_user_dept` (`dept_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `category` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `name` VARCHAR(128) NOT NULL,
  `parent_id` BIGINT NOT NULL DEFAULT 0,
  `sort_no` INT NOT NULL DEFAULT 1,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_category_parent` (`parent_id`),
  KEY `idx_category_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `style_event` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `description` VARCHAR(500) NOT NULL,
  `score_delta` DECIMAL(10,2) NOT NULL,
  `owner_user_id` BIGINT NOT NULL,
  `owner_name` VARCHAR(64) NOT NULL,
  `owner_username` VARCHAR(64) NOT NULL,
  `branch_name` VARCHAR(128) NOT NULL,
  `dept_name` VARCHAR(128) NOT NULL,
  `category_id` BIGINT NULL,
  `category_name` VARCHAR(128) NULL,
  `event_type` VARCHAR(64) NOT NULL,
  `occurred_at` DATE NOT NULL,
  `responsibility` VARCHAR(64) NULL,
  `style_summary_example` VARCHAR(500) NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_style_event_owner` (`owner_user_id`),
  KEY `idx_style_event_branch` (`branch_name`),
  KEY `idx_style_event_dept` (`dept_name`),
  KEY `idx_style_event_occurred` (`occurred_at`),
  KEY `idx_style_event_category` (`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `feedback` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `anonymous` TINYINT(1) NOT NULL DEFAULT 1,
  `reporter_name` VARCHAR(64) NULL,
  `reporter_contact` VARCHAR(64) NULL,
  `content` VARCHAR(1000) NOT NULL,
  `branch_name` VARCHAR(128) NOT NULL,
  `created_at` DATETIME NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_feedback_branch` (`branch_name`),
  KEY `idx_feedback_status` (`status`),
  KEY `idx_feedback_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `warning_status` (
  `warning_key` VARCHAR(200) NOT NULL,
  `status` VARCHAR(32) NOT NULL,
  `updated_at` DATETIME NOT NULL,
  PRIMARY KEY (`warning_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `system_setting` (
  `setting_key` VARCHAR(100) NOT NULL,
  `setting_value` VARCHAR(500) NOT NULL,
  `updated_at` DATETIME NOT NULL,
  PRIMARY KEY (`setting_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `platform_org_unit` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `code` VARCHAR(64) NOT NULL,
  `name` VARCHAR(128) NOT NULL,
  `dimension` VARCHAR(32) NOT NULL,
  `type` VARCHAR(32) NOT NULL,
  `parent_id` BIGINT NOT NULL DEFAULT 0,
  `path` VARCHAR(512) NOT NULL,
  `level_no` INT NOT NULL DEFAULT 1,
  `sort_no` INT NOT NULL DEFAULT 1,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `ext_json` VARCHAR(1000) NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_platform_org_code` (`code`),
  KEY `idx_platform_org_parent` (`parent_id`),
  KEY `idx_platform_org_path` (`path`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `platform_role` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `code` VARCHAR(64) NOT NULL,
  `name` VARCHAR(128) NOT NULL,
  `description` VARCHAR(500) NULL,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `builtin` TINYINT(1) NOT NULL DEFAULT 0,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_platform_role_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `platform_role_attr_def` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `attr_key` VARCHAR(64) NOT NULL,
  `attr_name` VARCHAR(128) NOT NULL,
  `value_type` VARCHAR(32) NOT NULL,
  `options_json` VARCHAR(1000) NULL,
  `sort_no` INT NOT NULL DEFAULT 1,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_platform_role_attr_key` (`attr_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `platform_role_attr_val` (
  `role_id` BIGINT NOT NULL,
  `attr_key` VARCHAR(64) NOT NULL,
  `attr_value` VARCHAR(500) NOT NULL,
  PRIMARY KEY (`role_id`, `attr_key`),
  KEY `idx_platform_role_attr_key` (`attr_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `platform_role_scope` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `role_id` BIGINT NOT NULL,
  `module_code` VARCHAR(64) NOT NULL,
  `scope_type` VARCHAR(32) NOT NULL,
  `org_unit_id` BIGINT NULL,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_platform_role_scope_role` (`role_id`),
  KEY `idx_platform_role_scope_org` (`org_unit_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `platform_account` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `username` VARCHAR(64) NOT NULL,
  `password` VARCHAR(128) NOT NULL,
  `display_name` VARCHAR(128) NOT NULL,
  `phone` VARCHAR(64) NULL,
  `email` VARCHAR(128) NULL,
  `is_manager` TINYINT(1) NOT NULL DEFAULT 0,
  `is_tuanwei` TINYINT(1) NOT NULL DEFAULT 0,
  `is_tuangan` TINYINT(1) NOT NULL DEFAULT 0,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_platform_account_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `platform_account_role` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `account_id` BIGINT NOT NULL,
  `role_id` BIGINT NOT NULL,
  `org_unit_id` BIGINT NOT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_platform_account_role` (`account_id`, `role_id`, `org_unit_id`),
  KEY `idx_platform_account_role_account` (`account_id`),
  KEY `idx_platform_account_role_role` (`role_id`),
  KEY `idx_platform_account_role_org` (`org_unit_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `event_rule_staff_positive` (
  `id` BIGINT NOT NULL,
  `dept_name` VARCHAR(128) NULL,
  `major_category` VARCHAR(128) NOT NULL,
  `minor_category` VARCHAR(128) NOT NULL,
  `scene_text` VARCHAR(500) NULL,
  `indicator_text` VARCHAR(500) NULL,
  `score_hint` VARCHAR(200) NULL,
  `style_summary_example_1` VARCHAR(500) NULL,
  `style_summary_example_2` VARCHAR(500) NULL,
  `style_summary_example_3` VARCHAR(500) NULL,
  `style_summary_example_4` VARCHAR(500) NULL,
  `style_summary_example` VARCHAR(500) NULL,
  `sort_no` INT NOT NULL DEFAULT 1,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_event_rule_staff_positive_dept` (`dept_name`),
  KEY `idx_event_rule_staff_positive_sort` (`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `event_rule_staff_alert` (
  `id` BIGINT NOT NULL,
  `dept_name` VARCHAR(128) NULL,
  `major_category` VARCHAR(128) NOT NULL,
  `minor_category` VARCHAR(128) NOT NULL,
  `scene_text` VARCHAR(500) NULL,
  `indicator_text` VARCHAR(500) NULL,
  `score_hint` VARCHAR(200) NULL,
  `style_summary_example_1` VARCHAR(500) NULL,
  `style_summary_example_2` VARCHAR(500) NULL,
  `style_summary_example_3` VARCHAR(500) NULL,
  `style_summary_example_4` VARCHAR(500) NULL,
  `style_summary_example` VARCHAR(500) NULL,
  `sort_no` INT NOT NULL DEFAULT 1,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_event_rule_staff_alert_dept` (`dept_name`),
  KEY `idx_event_rule_staff_alert_sort` (`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `event_rule_manager_positive` (
  `id` BIGINT NOT NULL,
  `dept_name` VARCHAR(128) NULL,
  `major_category` VARCHAR(128) NOT NULL,
  `minor_category` VARCHAR(128) NOT NULL,
  `scene_text` VARCHAR(500) NULL,
  `indicator_text` VARCHAR(500) NULL,
  `score_hint` VARCHAR(200) NULL,
  `style_summary_example_1` VARCHAR(500) NULL,
  `style_summary_example_2` VARCHAR(500) NULL,
  `style_summary_example_3` VARCHAR(500) NULL,
  `style_summary_example_4` VARCHAR(500) NULL,
  `style_summary_example` VARCHAR(500) NULL,
  `sort_no` INT NOT NULL DEFAULT 1,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_event_rule_manager_positive_dept` (`dept_name`),
  KEY `idx_event_rule_manager_positive_sort` (`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE `event_rule_manager_alert` (
  `id` BIGINT NOT NULL,
  `dept_name` VARCHAR(128) NULL,
  `major_category` VARCHAR(128) NOT NULL,
  `minor_category` VARCHAR(128) NOT NULL,
  `scene_text` VARCHAR(500) NULL,
  `indicator_text` VARCHAR(500) NULL,
  `score_hint` VARCHAR(200) NULL,
  `style_summary_example_1` VARCHAR(500) NULL,
  `style_summary_example_2` VARCHAR(500) NULL,
  `style_summary_example_3` VARCHAR(500) NULL,
  `style_summary_example_4` VARCHAR(500) NULL,
  `style_summary_example` VARCHAR(500) NULL,
  `sort_no` INT NOT NULL DEFAULT 1,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_event_rule_manager_alert_dept` (`dept_name`),
  KEY `idx_event_rule_manager_alert_sort` (`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO `sys_user` (`id`, `username`, `password`, `name`, `role`, `branch_name`, `dept_name`, `enabled`) VALUES
(1001, 'root',    '123456', '党总支管理员',     'ROOT_ADMIN',   '技术保障部党总支', '党总支办公室', 1),
(1002, 'branch',  '123456', '运行保障室管理员', 'BRANCH_ADMIN', '技术保障部党总支', '运行保障室',   1),
(1003, 'branch2', '123456', '装备维护室管理员', 'BRANCH_ADMIN', '技术保障部党总支', '装备维护室',   1),
(1004, 'staff',   '123456', '运行保障室员工甲', 'STAFF',        '技术保障部党总支', '运行保障室',   1),
(1005, 'staff2',  '123456', '装备维护室员工乙', 'STAFF',        '技术保障部党总支', '装备维护室',   1);

SET FOREIGN_KEY_CHECKS = 1;
