from app.subsystems.problem_collection.views.admin import bp as problem_collection_admin_bp

# 注册蓝图
from app.subsystems.problem_collection import bp

# 导入主视图（确保路由被注册）
from app.subsystems.problem_collection.views import main

# 注册管理员子蓝图
bp.register_blueprint(problem_collection_admin_bp)
