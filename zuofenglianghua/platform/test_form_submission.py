from app import create_app, db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule
from app.models.models import User, Section

app = create_app()

with app.app_context():
    print("测试表单提交流程...")
    
    # 获取测试数据
    rules = Rule.query.all()
    section = Section.query.first()
    
    if not section:
        print("错误：没有找到科室数据")
        exit(1)
    
    print(f"测试数据：")
    print(f"  科室：{section.name} (ID: {section.id})")
    print(f"  所属支部：{section.office.name} (ID: {section.office.id})")
    
    # 获取admin用户
    admin_user = User.query.filter_by(username='admin').first()
    
    if admin_user:
        print(f"\n模拟admin用户提交表单...")
        
        # 模拟表单数据
        form_data = {
            'section': str(section.id),  # 注意：表单提交的是字符串
            '反馈人': '测试用户',
            '问题类型': '民生需求',
            '问题来源': '座谈会',
            '收集日期': '2026-03-24',
            '问题描述': '测试问题描述',
            '解决方案': '测试解决方案',
            '责任人': '测试责任人',
            '解决进展': '待解决'
        }
        
        print(f"表单数据: {form_data}")
        
        try:
            # 获取支部和科室
            office_id = None
            section_id = None
            
            if admin_user.role == 'admin':
                section_id = form_data.get('section')
                print(f"admin角色，获取的section_id: {section_id}")
                if not section_id:
                    print("❌ 请选择反馈科室")
                else:
                    # 强制转换为整数
                    try:
                        section_id = int(section_id)
                        print(f"转换后的section_id: {section_id}")
                    except ValueError:
                        print("❌ 科室选择无效")
            
            # 根据科室获取对应的支部
            if section_id and not office_id:
                print(f"查询科室，ID: {section_id}")
                section_obj = Section.query.get(section_id)
                print(f"查询结果: {section_obj}")
                if section_obj:
                    office_id = section_obj.office_id
                    print(f"获取到的office_id: {office_id}")
                else:
                    print("❌ 科室不存在，请重新选择")
            
            if not office_id:
                print("❌ 无法确定反馈支部，请检查科室选择")
            else:
                # 创建问题记录
                problem = Problem(
                    office_id=office_id,
                    section_id=section_id
                )
                db.session.add(problem)
                db.session.flush()
                
                # 添加问题字段
                for rule in rules:
                    field_value = form_data.get(rule.field_name)
                    if field_value:
                        problem_field = ProblemField(
                            problem_id=problem.id,
                            field_name=rule.field_name,
                            field_value=field_value
                        )
                        db.session.add(problem_field)
                
                db.session.commit()
                print(f"✅ 成功创建问题记录，ID: {problem.id}")
                
                # 清理测试数据
                ProblemField.query.filter_by(problem_id=problem.id).delete()
                db.session.delete(problem)
                db.session.commit()
                print(f"✅ 测试数据已清理")
                
        except Exception as e:
            db.session.rollback()
            print(f"❌ 错误：{str(e)}")
    else:
        print("❌ 未找到admin用户")
    
    print("\n测试完成！")
