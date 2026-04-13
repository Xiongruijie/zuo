from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, StatRule

app = create_app()

with app.app_context():
    print("测试编辑功能...")
    
    # 测试编辑录入规则
    print("\n1. 测试编辑录入规则：")
    try:
        # 获取一个现有规则进行测试
        rule = Rule.query.first()
        if not rule:
            print("❌ 没有录入规则数据，无法测试编辑")
        else:
            print(f"编辑前规则：{rule.field_name} (类型: {rule.field_type})")
            
            # 修改规则
            original_name = rule.field_name
            rule.field_name = f'{original_name}_修改'
            rule.field_type = 'select'
            rule.allowed_values = '选项1,选项2,选项3'
            
            db.session.commit()
            print(f"✅ 成功修改规则：{rule.field_name} (类型: {rule.field_type})")
            
            # 恢复原始值
            rule.field_name = original_name
            rule.field_type = 'text'
            rule.allowed_values = None
            db.session.commit()
            print(f"✅ 已恢复原始值：{rule.field_name}")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 编辑录入规则失败：{str(e)}")
    
    # 测试编辑统计规则
    print("\n2. 测试编辑统计规则：")
    try:
        # 获取一个现有统计规则进行测试
        stat_rule = StatRule.query.first()
        if not stat_rule:
            print("❌ 没有统计规则数据，无法测试编辑")
        else:
            print(f"编辑前统计规则：{stat_rule.name} (图表类型: {stat_rule.chart_type})")
            
            # 修改统计规则
            original_name = stat_rule.name
            stat_rule.name = f'{original_name}_修改'
            stat_rule.chart_type = 'pie'
            
            db.session.commit()
            print(f"✅ 成功修改统计规则：{stat_rule.name} (图表类型: {stat_rule.chart_type})")
            
            # 恢复原始值
            stat_rule.name = original_name
            stat_rule.chart_type = 'bar'
            db.session.commit()
            print(f"✅ 已恢复原始值：{stat_rule.name}")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 编辑统计规则失败：{str(e)}")
    
    print("\n测试完成！")
