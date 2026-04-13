from app import create_app, db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule
from app.models.models import Office, Section, User

app = create_app()

with app.app_context():
    print("测试错误处理功能...")
    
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
    
    # 测试1：正常情况 - admin用户选择有效科室
    print("\n测试1：admin用户选择有效科室")
    try:
        section_id = section.id
        
        # 根据科室获取对应的支部
        section_obj = Section.query.get(section_id)
        if section_obj:
            office_id = section_obj.office_id
            
            # 创建问题记录
            problem = Problem(
                office_id=office_id,
                section_id=section_id
            )
            db.session.add(problem)
            db.session.flush()
            
            # 添加问题字段
            field_values = {
                '反馈人': '测试用户',
                '问题类型': '民生需求',
                '问题来源': '座谈会',
                '收集日期': '2026-03-24',
                '问题描述': '测试问题描述',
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
            
            # 清理测试数据
            ProblemField.query.filter_by(problem_id=problem.id).delete()
            db.session.delete(problem)
            db.session.commit()
            print(f"✅ 测试数据已清理")
            
        else:
            print(f"❌ 科室不存在，ID: {section_id}")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 错误：{str(e)}")
    
    # 测试2：测试无效科室ID
    print("\n测试2：测试无效科室ID")
    try:
        section_id = 999999  # 无效的科室ID
        
        # 根据科室获取对应的支部
        section_obj = Section.query.get(section_id)
        if section_obj:
            office_id = section_obj.office_id
            print(f"✅ 找到科室，支部ID: {office_id}")
        else:
            print(f"❌ 科室不存在，ID: {section_id}")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 错误：{str(e)}")
    
    # 测试3：测试空科室ID
    print("\n测试3：测试空科室ID")
    try:
        section_id = None
        
        if not section_id:
            print(f"❌ 科室ID为空")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 错误：{str(e)}")
    
    print("\n测试完成！")
