from app import create_app, db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule
from app.models.models import Office, Section, User

app = create_app()

with app.app_context():
    print("测试录入问题功能（模拟用户登录）...")
    
    # 获取测试数据
    office = Office.query.first()
    section = Section.query.first()
    rules = Rule.query.all()
    user = User.query.first()
    
    if not office:
        print("错误：没有找到支部数据")
        exit(1)
    
    if not section:
        print("错误：没有找到科室数据")
        exit(1)
    
    if not user:
        print("错误：没有找到用户数据")
        exit(1)
    
    print(f"测试数据：")
    print(f"  用户：{user.username} (角色: {user.role})")
    print(f"  支部：{office.name} (ID: {office.id})")
    print(f"  科室：{section.name} (ID: {section.id})")
    
    # 根据用户角色测试不同的录入逻辑
    test_cases = [
        {'role': 'department', 'office_id': office.id, 'section_id': section.id},
        {'role': 'office', 'office_id': office.id, 'section_id': section.id},
        {'role': 'section', 'office_id': office.id, 'section_id': section.id}
    ]
    
    for test_case in test_cases:
        print(f"\n测试角色：{test_case['role']}")
        
        try:
            # 创建问题记录
            problem = Problem(
                office_id=test_case['office_id'],
                section_id=test_case['section_id']
            )
            db.session.add(problem)
            db.session.flush()
            
            # 添加问题字段
            field_values = {
                '反馈人': f'{user.username}_测试',
                '问题类型': '民生需求',
                '问题来源': '座谈会',
                '收集日期': '2026-03-24',
                '问题描述': f'{test_case["role"]}角色测试问题描述',
                '解决方案': f'{test_case["role"]}角色测试解决方案',
                '责任人': '测试责任人',
                '解决进展': '待解决'
            }
            
            for rule in rules:
                if rule.field_name in field_values:
                    problem_field = ProblemField(
                        problem_id=problem.id,
                        field_name=rule.field_name,
                        field_value=field_values[rule.field_name]
                    )
                    db.session.add(problem_field)
            
            db.session.commit()
            print(f"✅ 成功创建问题记录，ID: {problem.id}")
            
            # 验证数据
            created_problem = Problem.query.get(problem.id)
            if created_problem:
                print(f"✅ 验证：问题记录存在")
                fields = ProblemField.query.filter_by(problem_id=problem.id).all()
                print(f"✅ 验证：创建了 {len(fields)} 个字段")
                
                # 清理测试数据
                ProblemField.query.filter_by(problem_id=problem.id).delete()
                db.session.delete(created_problem)
                db.session.commit()
                print(f"✅ 测试数据已清理")
                
        except Exception as e:
            db.session.rollback()
            print(f"❌ 错误：{str(e)}")
    
    print("\n测试完成！")
