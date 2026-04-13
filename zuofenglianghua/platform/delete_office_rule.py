from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule

app = create_app()

with app.app_context():
    print("删除重复的反馈科室规则...")
    
    # 查找反馈科室规则
    rule = Rule.query.filter_by(field_name='反馈科室').first()
    
    if rule:
        print(f"找到反馈科室规则，ID: {rule.id}")
        db.session.delete(rule)
        db.session.commit()
        print("✅ 成功删除反馈科室规则")
        
        # 更新后续规则的order值
        Rule.query.filter(Rule.order > rule.order).update({Rule.order: Rule.order - 1})
        db.session.commit()
        print("✅ 已更新后续规则的顺序")
    else:
        print("❌ 未找到反馈科室规则")
    
    print("\n删除完成！")
