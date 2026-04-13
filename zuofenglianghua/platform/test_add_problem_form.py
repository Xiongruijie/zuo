from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule

app = create_app()

with app.app_context():
    print("检查录入规则...")
    
    rules = Rule.query.all()
    print(f"共有 {len(rules)} 条录入规则：")
    
    for rule in rules:
        print(f"  - {rule.field_name} (类型: {rule.field_type}, 必填: {rule.is_required})")
    
    # 检查是否有重复的反馈科室字段
    office_rules = [rule for rule in rules if rule.field_name == '反馈科室']
    if office_rules:
        print(f"\n⚠️ 发现 {len(office_rules)} 条反馈科室规则")
        for rule in office_rules:
            print(f"  - ID: {rule.id}, 类型: {rule.field_type}")
    else:
        print("\n✅ 没有找到反馈科室规则")
    
    print("\n检查完成！")
