from app import create_app, db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule
from app.models.models import Office, Section, User

app = create_app()

with app.app_context():
    print("测试所有角色的录入问题功能...")
    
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
    
    # 获取所有用户进行测试
    users = User.query.all()
    
    for user in users:
        print(f"\n测试用户：{user.username} (角色: {user.role})")
        
        try:
            # 根据用户角色设置office_id和section_id
            office_id = None
            section_id = None
            
            if user.role == 'department':
                section_id = section.id
            elif user.role == 'office':
                office_id = user.office_id
                section_id = section.id
            elif user.role == 'section':
                office_id = user.section.office_id
                section_id = user.section_id
            elif user.role == 'admin':
                section_id = section.id
            
            # 根据科室获取对应的支部
            if section_id and not office_id:
                section_obj = Section.query.get(section_id)
                if section_obj:
                    office_id = section_obj.office_id
            
            if not office_id:
                print(f"❌ 无法确定反馈支部")
                continue
            
            # 创建问题记录
            problem = Problem(
                office_id=office_id,
                section_id=section_id
            )
            db.session.add(problem)
            db.session.flush()
            
            # 添加问题字段
            field_values = {
                '反馈人': f'{user.username}_测试',
                '问题类型': '民生需求',
                '问题来源': '座谈会',
                '收集日期': '2026-03-24',
                '问题描述': f'{user.username}测试问题描述',
                '解决方案': f'{user.username}测试解决方案',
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
            print(f"✅ 问题关联的科室ID: {problem.section_id}")
            
            # 验证数据
            created_problem = Problem.query.get(problem.id)
            if created_problem:
                print(f"✅ 验证：问题记录存在")
                
                # 清理测试数据
                ProblemField.query.filter_by(problem_id=problem.id).delete()
                db.session.delete(created_problem)
                db.session.commit()
                print(f"✅ 测试数据已清理")
                
        except Exception as e:
            db.session.rollback()
            print(f"❌ 错误：{str(e)}")
    
    print("\n测试完成！")
