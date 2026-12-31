#!/bin/bash

set -e

echo "========================================="
echo "  Tiku 题库系统 - 树莓派一键部署脚本"
echo "========================================="

if ! grep -q "Raspberry Pi" /proc/device-tree/model 2>/dev/null && ! grep -q "raspberrypi" /etc/hostname 2>/dev/null; then
    echo "[警告] 未检测到树莓派环境，继续部署可能存在兼容性问题"
    read -p "是否继续？(y/N): " confirm
    if [ "$confirm" != "y" ] && [ "$confirm" != "Y" ]; then
        echo "部署已取消"
        exit 1
    fi
fi

echo "[1/7] 检查并安装 Python3 和 pip..."
if ! command -v python3 &> /dev/null; then
    echo "正在安装 Python3..."
    apt-get update
    apt-get install -y python3 python3-pip
else
    echo "Python3 已安装: $(python3 --version)"
fi

if ! command -v pip3 &> /dev/null; then
    echo "正在安装 pip3..."
    apt-get update
    apt-get install -y python3-pip
else
    echo "pip3 已安装: $(pip3 --version)"
fi

echo "[2/7] 创建 /opt/tiku/ 目录..."
mkdir -p /opt/tiku
cp -r . /opt/tiku/

echo "[3/7] 安装 Python 依赖..."
pip3 install -r /opt/tiku/requirements.txt

echo "[4/7] 初始化数据库..."
cd /opt/tiku
python3 init_db.py

echo "[5/7] 创建 systemd 服务文件..."
cat > /etc/systemd/system/tiku.service << 'EOF'
[Unit]
Description=Tiku 题库系统
After=network.target

[Service]
User=post
WorkingDirectory=/opt/tiku
ExecStart=python3 -m uvicorn main:app --host 0.0.0.0 --port 8000
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
EOF

echo "[6/7] 启用并启动服务..."
systemctl daemon-reload
systemctl enable tiku
systemctl start tiku

echo "[7/7] 检查服务状态..."
sleep 2
systemctl status tiku --no-pager

echo ""
echo "========================================="
echo "  部署完成！"
echo "========================================="
echo ""
echo "  访问地址: http://$(hostname -I | awk '{print $1}'):8000"
echo ""
echo "  服务管理命令:"
echo "    查看状态: sudo systemctl status tiku"
echo "    停止服务: sudo systemctl stop tiku"
echo "    重启服务: sudo systemctl restart tiku"
echo "    查看日志: sudo journalctl -u tiku -f"
echo ""
