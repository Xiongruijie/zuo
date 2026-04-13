#!/bin/bash

echo "正在启动办实事问题收集系统..."
echo "====================================="

# 检查Docker是否安装
if ! command -v docker &> /dev/null; then
    echo "错误：Docker未安装，请先安装Docker"
    exit 1
fi

# 检查Docker Compose是否安装
if ! command -v docker-compose &> /dev/null; then
    echo "错误：Docker Compose未安装，请先安装Docker Compose"
    exit 1
fi

# 构建并启动容器
echo "正在构建容器..."
docker-compose up -d --build

echo "====================================="
echo "系统启动成功！"
echo "访问地址：http://服务器IP:5000"
echo "管理员账号：admin"
echo "默认密码：123456"