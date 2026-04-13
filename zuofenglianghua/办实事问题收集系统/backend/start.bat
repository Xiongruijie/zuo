@echo off
chcp 65001 >nul

echo 正在启动办实事问题收集系统...
echo =====================================

REM 检查Docker是否安装
docker --version >nul 2>&1
if %errorlevel% neq 0 (
    echo 错误：Docker未安装，请先安装Docker
    pause
    exit /b 1
)

REM 检查Docker Compose是否安装
docker-compose --version >nul 2>&1
if %errorlevel% neq 0 (
    echo 错误：Docker Compose未安装，请先安装Docker Compose
    pause
    exit /b 1
)

REM 构建并启动容器
echo 正在构建容器...
docker-compose up -d --build

echo =====================================
echo 系统启动成功！
echo 访问地址：http://服务器IP:5000
echo 管理员账号：admin
echo 默认密码：123456
pause