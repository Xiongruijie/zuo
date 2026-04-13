from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField
from app.models.models import Office, Section, Department

app = create_app()
with app.app_context():
    print("数据库内容检查：")
    print("\n1. 录入规则：")
    rules = Rule.query.all()
    for rule in rules:
        print(f"  - {rule.field_name} (类型: {rule.field_type}, 必填: {rule.is_required})")
    
    print("\n2. 部门：")
    departments = Department.query.all()
    for dept in departments:
        print(f"  - {dept.name}")
    
    print("\n3. 支部：")
    offices = Office.query.all()
    for office in offices:
        print(f"  - {office.name} (所属部门: {office.department.name})")
    
    print("\n4. 科室：")
    sections = Section.query.all()
    for section in sections:
        print(f"  - {section.name} (所属支部: {section.office.name})")
    
    print("\n5. 问题数据：")
    problems = Problem.query.all()
    print(f"   问题总数: {len(problems)}")
    for problem in problems[:5]:  # 只显示前5条
        print(f"   问题ID: {problem.id}, 支部: {problem.office.name if problem.office else '无'}, 科室: {problem.section.name if problem.section else '无'}")
        fields = ProblemField.query.filter_by(problem_id=problem.id).all()
        for field in fields:
            print(f"     - {field.field_name}: {field.field_value}")
