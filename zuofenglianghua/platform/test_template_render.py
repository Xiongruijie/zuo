from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField
from app.models.models import Office, Section, User

app = create_app()

with app.app_context():
    print("测试模板渲染...")
    
    # 获取所有规则
    rules = Rule.query.order_by(Rule.order).all()
    
    # 获取所有问题
    problems = Problem.query.all()
    
    # 测试模板逻辑
    print("\n测试表格头渲染:")
    print("表头应该包含: 序号, 反馈支部", end="")
    for rule in rules:
        if rule.is_display_in_list:
            print(f", {rule.field_name}", end="")
    print(", 操作")
    
    print("\n测试表格数据渲染:")
    for i, problem in enumerate(problems[:2], 1):
        print(f"\n第{i}行数据:")
        print(f"  序号: {i}")
        print(f"  反馈支部: {problem.office.name if problem.office else '无'}")
        
        # 获取问题字段
        fields = ProblemField.query.filter_by(problem_id=problem.id).all()
        field_dict = {field.field_name: field.field_value for field in fields}
        
        for rule in rules:
            if rule.is_display_in_list:
                field_value = field_dict.get(rule.field_name, '')
                print(f"  {rule.field_name}: {field_value}")
