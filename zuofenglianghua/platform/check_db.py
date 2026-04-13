import sys
import os

# 添加项目根目录到Python路径
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from app import create_app, db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule, StatRule

app = create_app()

with app.app_context():
    # 检查数据库表是否存在
    print('检查数据库表...')
    
    # 获取所有表名
    from sqlalchemy import inspect
    inspector = inspect(db.engine)
    tables = inspector.get_table_names()
    print(f'数据库表: {tables}')
    
    # 检查办实事问题收集系统的表
    problem_tables = ['problem', 'problem_field', 'rule', 'stat_rule']
    for table in problem_tables:
        if table in tables:
            print(f'✅ {table} 表存在')
        else:
            print(f'❌ {table} 表不存在')
    
    # 检查规则数据
    print('\n检查规则数据...')
    rules_count = Rule.query.count()
    print(f'规则数量: {rules_count}')
    
    # 检查统计规则数据
    stat_rules_count = StatRule.query.count()
    print(f'统计规则数量: {stat_rules_count}')
