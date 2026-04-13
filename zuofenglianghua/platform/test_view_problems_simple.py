from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField
from app.models.models import Office, Section, User
from app.subsystems.problem_collection.views.main import bp

app = create_app()

with app.app_context():
    print("测试问题清单视图函数...")
    
    # 获取所有规则
    rules = Rule.query.order_by(Rule.order).all()
    
    print(f"规则总数: {len(rules)}")
    print("规则列表:")
    for rule in rules:
        print(f"  ID: {rule.id}, 字段名: {rule.field_name}, 类型: {rule.field_type}, is_display_in_list: {rule.is_display_in_list}")
    
    # 获取所有问题
    problems = Problem.query.all()
    
    print(f"\n问题总数: {len(problems)}")
    
    # 模拟视图函数的逻辑
    print("\n模拟模板渲染逻辑:")
    for problem in problems[:2]:  # 只显示前2个问题
        print(f"\n问题ID: {problem.id}")
        print(f"  反馈支部: {problem.office.name if problem.office else '无'}")
        
        # 获取问题字段
        fields = ProblemField.query.filter_by(problem_id=problem.id).all()
        field_dict = {field.field_name: field.field_value for field in fields}
        
        print("  表格行内容:")
        print("    序号, 反馈支部", end="")
        
        # 显示需要显示的字段
        for rule in rules:
            if rule.is_display_in_list:
                print(f", {rule.field_name}", end="")
                
                # 获取字段值
                field_value = field_dict.get(rule.field_name, '')
                print(f"({field_value})", end="")
        
        print("\n")
