from app import create_app, db
from app.models.models import User

app = create_app()

with app.app_context():
    print("用户列表：")
    users = User.query.all()
    for user in users:
        print(f"  {user.username} - 角色: {user.role}, 部门: {user.department.name if user.department else None}, 支部: {user.office.name if user.office else None}, 科室: {user.section.name if user.section else None}")
