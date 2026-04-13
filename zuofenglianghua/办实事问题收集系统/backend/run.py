from app import create_app, db
from app.models.models import User, Department, Office, Section, Rule, StatRule

print("启动应用...")
app = create_app()
print("应用创建成功")

@app.shell_context_processor
def make_shell_context():
    return {'db': db, 'User': User, 'Department': Department, 'Office': Office, 'Rule': Rule, 'StatRule': StatRule}

if __name__ == '__main__':
    try:
        print("进入主程序...")
        with app.app_context():
            print("进入应用上下文")
            
            # 创建所有表
            db.create_all()
            print("表创建成功")
            
            # 创建默认管理员用户
            admin = User.query.filter_by(username='admin').first()
            if not admin:
                admin = User(username='admin', role='admin')
                admin.set_password('admin123')
                db.session.add(admin)
                print("创建管理员用户")
            
            # 创建默认部门和支部
            if Department.query.count() == 0:
                # 创建部门：技术保障部党总支部
                dept = Department(name='技术保障部党总支部')
                db.session.add(dept)
                db.session.flush()
                print("创建部门：技术保障部党总支部")
                
                # 创建部门管理员用户
                dept_user = User(username='tech_dept', department_id=dept.id, role='department')
                dept_user.set_password('123456')
                db.session.add(dept_user)
                print("创建部门用户：tech_dept")
                
                # 创建支部
                office1 = Office(name='运行保障室党支部', department_id=dept.id)
                office2 = Office(name='装备维护室党支部', department_id=dept.id)
                office3 = Office(name='技术综合党支部', department_id=dept.id)
                db.session.add_all([office1, office2, office3])
                db.session.flush()
                print("创建支部")
                
                # 创建支部用户
                office1_user = User(username='operation_office', department_id=dept.id, office_id=office1.id, role='office')
                office1_user.set_password('123456')
                office2_user = User(username='equipment_office', department_id=dept.id, office_id=office2.id, role='office')
                office2_user.set_password('123456')
                office3_user = User(username='tech_office', department_id=dept.id, office_id=office3.id, role='office')
                office3_user.set_password('123456')
                db.session.add_all([office1_user, office2_user, office3_user])
                print("创建支部用户")
                
                # 创建科室
                # 运行保障室党支部下面的科室
                section1 = Section(name='运行保障室', office_id=office1.id)
                db.session.add(section1)
                db.session.flush()
                
                # 创建科室用户
                section1_user = User(username='operation_section', department_id=dept.id, office_id=office1.id, section_id=section1.id, role='section')
                section1_user.set_password('123456')
                db.session.add(section1_user)
                print("创建科室：运行保障室")
                
                # 装备维护室党支部下面的科室
                section2 = Section(name='装备维护室', office_id=office2.id)
                db.session.add(section2)
                db.session.flush()
                
                # 创建科室用户
                section2_user = User(username='equipment_section', department_id=dept.id, office_id=office2.id, section_id=section2.id, role='section')
                section2_user.set_password('123456')
                db.session.add(section2_user)
                print("创建科室：装备维护室")
                
                # 技术综合党支部下面的科室
                section3 = Section(name='技术室', office_id=office3.id)
                section4 = Section(name='综合室', office_id=office3.id)
                section5 = Section(name='数据服务室', office_id=office3.id)
                db.session.add_all([section3, section4, section5])
                db.session.flush()
                
                # 创建科室用户
                section3_user = User(username='tech_section', department_id=dept.id, office_id=office3.id, section_id=section3.id, role='section')
                section3_user.set_password('123456')
                section4_user = User(username='general_section', department_id=dept.id, office_id=office3.id, section_id=section4.id, role='section')
                section4_user.set_password('123456')
                section5_user = User(username='data_section', department_id=dept.id, office_id=office3.id, section_id=section5.id, role='section')
                section5_user.set_password('123456')
                db.session.add_all([section3_user, section4_user, section5_user])
                print("创建科室：技术室、综合室、数据服务室")
            
            # 创建默认规则
            if Rule.query.count() == 0:
                rules = [
                    Rule(field_name='问题来源', field_type='select', allowed_values='总支调研,群众反馈,其他', is_required=True, order=1),
                    Rule(field_name='问题类型', field_type='select', allowed_values='设备问题,服务问题,管理问题,其他', is_required=True, order=2),
                    Rule(field_name='反馈人', field_type='text', is_required=True, order=3),
                    Rule(field_name='收集日期', field_type='date', is_required=True, order=4),
                    Rule(field_name='问题描述', field_type='textarea', is_required=True, order=5),
                    Rule(field_name='问题分析或解决方案', field_type='textarea', is_required=False, order=6),
                    Rule(field_name='责任人', field_type='text', is_required=False, order=7),
                    Rule(field_name='解决情况', field_type='select', allowed_values='已解决,处理中,持续关注', is_required=True, order=8)
                ]
                db.session.add_all(rules)
                db.session.flush()
                print("创建默认规则")
            
            # 创建默认统计规则
            if StatRule.query.count() == 0:
                stat_rules = [
                    StatRule(name='各反馈科室反馈的问题数对比', field_name='反馈科室', chart_type='bar', is_active=True, order=1),
                    StatRule(name='各科室解决问题数对比', field_name='解决情况', chart_type='bar', is_active=True, order=2),
                    StatRule(name='发现的问题类型对比', field_name='问题类型', chart_type='pie', is_active=True, order=3),
                    StatRule(name='问题解决率对比', field_name='解决情况', chart_type='pie', is_active=True, order=4)
                ]
                db.session.add_all(stat_rules)
                print("创建默认统计规则")
            
            db.session.commit()
            print("数据库初始化完成")
        
        print("启动服务器...")
        app.run(debug=True)
    except Exception as e:
        print(f"错误: {e}")
        import traceback
        traceback.print_exc()