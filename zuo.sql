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
DROP TABLE IF EXISTS `warning_status`;
DROP TABLE IF EXISTS `feedback`;
DROP TABLE IF EXISTS `style_event`;
DROP TABLE IF EXISTS `category`;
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

INSERT INTO `sys_user` (`id`, `username`, `password`, `name`, `role`, `branch_name`, `dept_name`, `enabled`) VALUES
(1001, 'root',    '123456', '技术保障部党总支管理员', 'ROOT_ADMIN',   '技术保障部党总支', '党总支办公室', 1),
(1002, 'branch',  '123456', '运行保障室管理员',       'BRANCH_ADMIN', '技术保障部党总支', '运行保障室',   1),
(1003, 'branch2', '123456', '装备维护室管理员',       'BRANCH_ADMIN', '技术保障部党总支', '装备维护室',   1),
(1004, 'staff',   '123456', '运行保障室员工甲',       'STAFF',        '技术保障部党总支', '运行保障室',   1),
(1005, 'staff2',  '123456', '装备维护室员工乙',       'STAFF',        '技术保障部党总支', '装备维护室',   1);

INSERT INTO `category` (`id`, `name`, `parent_id`, `sort_no`, `enabled`) VALUES
(2001, '正面事件',   0,    1, 1),
(2002, '负面事件',   0,    2, 1),
(2003, '服务群众',   2001, 1, 1),
(2004, '纪律作风',   2002, 1, 1);

INSERT INTO `style_event`
(`id`, `description`, `score_delta`, `owner_user_id`, `owner_name`, `owner_username`, `branch_name`, `dept_name`, `category_id`, `category_name`, `event_type`, `occurred_at`, `responsibility`) VALUES
(3001, '主动加班完成专项任务',    5.00, 1004, '运行保障室员工甲', 'staff',   '技术保障部党总支', '运行保障室', 2003, '服务群众', '正面事件', '2026-02-13', '运行保障室员工甲'),
(3002, '服务投诉处理不及时',     -8.00, 1004, '运行保障室员工甲', 'staff',   '技术保障部党总支', '运行保障室', 2004, '纪律作风', '负面事件', '2026-02-17', '运行保障室员工甲'),
(3003, '设备巡检计划提前完成',    4.00, 1003, '装备维护室管理员', 'branch2', '技术保障部党总支', '装备维护室', 2003, '服务群众', '正面事件', '2026-02-20', '装备维护室管理员'),
(3004, '设备维护记录填报延迟',   -6.00, 1005, '装备维护室员工乙', 'staff2',  '技术保障部党总支', '装备维护室', 2004, '纪律作风', '负面事件', '2026-02-24', '装备维护室员工乙');

SET FOREIGN_KEY_CHECKS = 1;
