from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField

app = create_app()

with app.app_context():
    print("测试字段查询...")
    
    # 获取所有规则
    rules = Rule.query.order_by(Rule.order).all()
    
    # 获取第一个问题
    problem = Problem.query.first()
    
    print(f"问题ID: {problem.id}")
    print(f"反馈支部: {problem.office.name if problem.office else '无'}")
    
    # 测试字段查询
    print("\n测试字段查询:")
    
    # 方法1: 使用all()
    fields1 = problem.fields.all()
    print(f"使用all(): 找到 {len(fields1)} 个字段")
    for field in fields1:
        print(f"  {field.field_name}: {field.field_value}")
    
    # 方法2: 直接查询
    fields2 = ProblemField.query.filter_by(problem_id=problem.id).all()
    print(f"\n直接查询: 找到 {len(fields2)} 个字段")
    for field in fields2:
        print(f"  {field.field_name}: {field.field_value}")
    
    # 测试模板逻辑
    print("\n测试模板逻辑:")
    for rule in rules:
        if rule.is_display_in_list:
            field_value = ''
            for field in problem.fields.all():
                if field.field_name == rule.field_name:
                    field_value = field.field_value
                    break
            print(f"  {rule.field_name}: '{field_value}'")
