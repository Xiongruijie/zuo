from app import create_app, db
from app.models.models import User, Department, Office, Section

app = create_app()

def init_db():
    db.create_all()
    
    # 创建默认管理员账户
    if User.query.filter_by(username='admin').first() is None:
        admin = User(username='admin', role='admin')
        admin.set_password('admin123')
        db.session.add(admin)
        db.session.commit()
    
    # 创建示例部门、支部和科室（如果不存在）
    if Department.query.count() == 0:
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

if __name__ == '__main__':
    with app.app_context():
        init_db()
    app.run(debug=True)
