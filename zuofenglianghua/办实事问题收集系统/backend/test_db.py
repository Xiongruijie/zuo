from app import create_app, db
from app.models.models import User, Department, Office, Rule, StatRule

print("测试数据库连接...")

try:
    app = create_app()
    print("应用创建成功")
    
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
        
        db.session.commit()
        print("数据库初始化完成")
        
except Exception as e:
    print(f"错误: {e}")
    import traceback
    traceback.print_exc()