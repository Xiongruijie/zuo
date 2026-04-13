from app import create_app, db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule
from app.models.models import Office, Section, User

app = create_app()

with app.app_context():
    print("调试录入问题功能...")
    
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
    
    # 测试admin角色
    admin_user = User.query.filter_by(username='admin').first()
    
    if admin_user:
        print(f"\n测试admin用户：{admin_user.username}")
        
        try:
            # 模拟表单提交
            section_id = section.id
            
            # 根据科室获取对应的支部
            section_obj = Section.query.get(section_id)
            if section_obj:
                office_id = section_obj.office_id
                print(f"根据科室 {section_obj.name} 匹配到支部ID: {office_id}")
                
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
    else:
        print("❌ 未找到admin用户")
    
    print("\n调试完成！")
