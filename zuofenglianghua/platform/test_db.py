from app import create_app, db
from app.models.models import User, Department, Office, Section
from app.subsystems.problem_collection.models.models import Rule, StatRule

app = create_app()

with app.app_context():
    # 创建数据库表
    print('创建数据库表...')
    db.create_all()
    
    # 创建默认管理员账户
    if User.query.filter_by(username='admin').first() is None:
        print('创建默认管理员账户...')
        admin = User(username='admin', role='admin')
        admin.set_password('admin123')
        db.session.add(admin)
        db.session.commit()
    
    # 创建示例部门、支部和科室（如果不存在）
    if Department.query.count() == 0:
        print('创建示例部门、支部和科室...')
        dept = Department(name='技术保障部')
        db.session.add(dept)
        db.session.flush()
        
        office = Office(name='技术保障部党总支部', department_id=dept.id)
        db.session.add(office)
        db.session.flush()
        
        sections = [
            Section(name='装备维护室', office_id=office.id),
            Section(name='运行保障室', office_id=office.id),
            Section(name='技术综合室', office_id=office.id)
        ]
        db.session.add_all(sections)
        db.session.commit()
    
    # 创建示例用户
    if User.query.filter_by(role='department').first() is None:
        print('创建示例用户...')
        dept = Department.query.first()
        office = Office.query.first()
        section = Section.query.first()
        
        dept_user = User(username='department', department_id=dept.id, role='department')
        dept_user.set_password('123456')
        
        office_user = User(username='office', office_id=office.id, role='office')
        office_user.set_password('123456')
        
        section_user = User(username='section', section_id=section.id, role='section')
        section_user.set_password('123456')
        
        db.session.add_all([dept_user, office_user, section_user])
        db.session.commit()
    
    # 创建办实事问题收集系统的默认规则
    if Rule.query.count() == 0:
        print('创建办实事问题收集系统默认规则...')
        rules = [
            Rule(field_name='反馈人', field_type='text', is_required=True, order=1, is_display_in_list=True),
            Rule(field_name='问题类型', field_type='select', allowed_values='民生需求,工作建议,意见反馈,其他', is_required=True, order=2, is_display_in_list=True),
            Rule(field_name='问题来源', field_type='select', allowed_values='座谈会,问卷调查,日常反馈,其他', is_required=True, order=3, is_display_in_list=True),
            Rule(field_name='收集日期', field_type='date', is_required=True, order=4, is_display_in_list=True),
            Rule(field_name='问题描述', field_type='textarea', is_required=True, order=5, is_display_in_list=True),
            Rule(field_name='解决方案', field_type='textarea', is_required=True, order=6, is_display_in_list=True),
            Rule(field_name='责任人', field_type='text', is_required=True, order=7, is_display_in_list=True),
            Rule(field_name='解决进展', field_type='select', allowed_values='已解决,处理中,待解决', is_required=True, order=8, is_display_in_list=True)
        ]
        db.session.add_all(rules)
        db.session.commit()
    
    # 创建统计规则
    if StatRule.query.count() == 0:
        print('创建统计规则...')
        stat_rules = [
            StatRule(name='问题类型统计', field_name='问题类型', chart_type='bar', user_type='all', order=1),
            StatRule(name='问题来源统计', field_name='问题来源', chart_type='pie', user_type='all', order=2),
            StatRule(name='解决进展统计', field_name='解决进展', chart_type='bar', user_type='all', order=3)
        ]
        db.session.add_all(stat_rules)
        db.session.commit()
    
    print('数据库初始化完成！')
    print('管理员账户：admin / admin123')
    print('部门用户：department / 123456')
    print('支部用户：office / 123456')
    print('科室用户：section / 123456')
