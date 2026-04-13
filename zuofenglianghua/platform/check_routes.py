import sys
import os

# 添加项目根目录到Python路径
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from app import create_app

app = create_app()

print('所有路由:')
for rule in app.url_map.iter_rules():
    print(f'{rule.rule} -> {rule.endpoint}')

print('\n办实事问题收集系统路由:')
for rule in app.url_map.iter_rules():
    if 'problem' in rule.endpoint:
        print(f'{rule.rule} -> {rule.endpoint}')
