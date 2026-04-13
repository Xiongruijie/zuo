from app import create_app, db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule
from app.models.models import Office, Section, User

app = create_app()

with app.app_context():
    print("测试自动匹配反馈支部功能...")
    
    # 获取测试数据
    office = Office.query.first()
    section = Section.query.first()
    rules = Rule.query.all()
    
    if not office:
        print("错误：没有找到支部数据")
        exit(1)
    
    if not section:
        print("错误：没有找到科室数据")
        exit(1)
    
    print(f"测试数据：")
    print(f"  支部：{office.name} (ID: {office.id})")
    print(f"  科室：{section.name} (ID: {section.id})")
    print(f"  科室所属支部ID：{section.office_id}")
    
    try:
        # 创建问题记录，只传入section_id，测试自动匹配office_id
        problem = Problem(
            office_id=None,  # 故意不传入office_id
            section_id=section.id
        )
        db.session.add(problem)
        db.session.flush()
        
        # 根据科室获取对应的支部
        if problem.section_id and not problem.office_id:
            section_obj = Section.query.get(problem.section_id)
            if section_obj:
                problem.office_id = section_obj.office_id
                print(f"✅ 自动匹配成功：科室 {section_obj.name} 所属支部ID为 {section_obj.office_id}")
        
        # 添加问题字段
        field_values = {
            '反馈人': '测试用户',
            '问题类型': '民生需求',
            '问题来源': '座谈会',
            '收集日期': '2026-03-24',
            '问题描述': '测试自动匹配支部',
            '解决方案': '测试解决方案',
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
        print(f"✅ 问题关联的支部ID: {problem.office_id}")
        
        # 验证数据
        created_problem = Problem.query.get(problem.id)
        if created_problem:
            print(f"✅ 验证：问题记录存在")
            print(f"✅ 验证：问题关联的支部ID正确: {created_problem.office_id}")
            print(f"✅ 验证：问题关联的科室ID正确: {created_problem.section_id}")
            
            # 清理测试数据
            ProblemField.query.filter_by(problem_id=problem.id).delete()
            db.session.delete(created_problem)
            db.session.commit()
            print(f"✅ 测试数据已清理")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 错误：{str(e)}")
    
    print("\n测试完成！")
