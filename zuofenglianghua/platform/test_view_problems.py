from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField
from app.models.models import Office, Section, User
from flask_login import current_user

app = create_app()

with app.app_context():
    print("测试问题清单视图...")
    
    # 获取所有规则
    rules = Rule.query.order_by(Rule.order).all()
    
    print(f"规则总数: {len(rules)}")
    print("需要显示的规则:")
    for rule in rules:
        if rule.is_display_in_list:
            print(f"  - {rule.field_name}")
    
    # 获取所有问题
    problems = Problem.query.all()
    
    print(f"\n问题总数: {len(problems)}")
    print("问题详情:")
    for problem in problems:
        print(f"\n问题ID: {problem.id}")
        print(f"  反馈支部: {problem.office.name if problem.office else '无'}")
        
        # 获取问题字段
        fields = ProblemField.query.filter_by(problem_id=problem.id).all()
        print(f"  字段数量: {len(fields)}")
        
        # 按规则查找字段值
        print("  显示字段值:")
        for rule in rules:
            if rule.is_display_in_list:
                field_value = None
                for field in fields:
                    if field.field_name == rule.field_name:
                        field_value = field.field_value
                        break
                print(f"    {rule.field_name}: {field_value}")
