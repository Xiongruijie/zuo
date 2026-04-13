from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField

app = create_app()

with app.app_context():
    print("调试规则数据...")
    
    # 查询所有规则
    rules = Rule.query.order_by(Rule.order).all()
    
    print(f"共有 {len(rules)} 条规则:")
    for rule in rules:
        print(f"ID: {rule.id}, 字段名: {rule.field_name}, 类型: {rule.field_type}, is_display_in_list: {rule.is_display_in_list}")
    
    print("\n查询问题数据...")
    problems = Problem.query.all()
    
    print(f"共有 {len(problems)} 个问题:")
    for problem in problems:
        print(f"问题ID: {problem.id}, 支部: {problem.office.name if problem.office else '无'}")
        fields = ProblemField.query.filter_by(problem_id=problem.id).all()
        print(f"  字段数量: {len(fields)}")
        for field in fields:
            print(f"    {field.field_name}: {field.field_value}")
