from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule

app = create_app()

with app.app_context():
    print("更新规则设置...")
    
    # 更新收集日期字段的显示设置
    rule = Rule.query.filter_by(field_name='收集日期').first()
    if rule:
        rule.is_display_in_list = True
        print(f"已将收集日期字段的is_display_in_list设置为: {rule.is_display_in_list}")
        db.session.commit()
    else:
        print("未找到收集日期规则")
    
    # 打印更新后的规则信息
    rules = Rule.query.order_by(Rule.order).all()
    print("\n更新后的规则信息:")
    for rule in rules:
        print(f"字段名: {rule.field_name}, is_display_in_list: {rule.is_display_in_list}")
