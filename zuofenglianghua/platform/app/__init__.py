from flask import Flask
from flask_sqlalchemy import SQLAlchemy
from flask_login import LoginManager
from app.config import Config

db = SQLAlchemy()
login_manager = LoginManager()
login_manager.login_view = 'auth.login'

def create_app(config_class=Config):
    app = Flask(__name__)
    app.config.from_object(config_class)
    
    db.init_app(app)
    login_manager.init_app(app)
    
    # 创建上传目录
    import os
    os.makedirs(app.config['UPLOAD_FOLDER'], exist_ok=True)
    
    # 注册蓝图
    from app.views import platform, auth, profile, user_management
    app.register_blueprint(platform.bp)
    app.register_blueprint(auth.bp)
    app.register_blueprint(profile.bp)
    app.register_blueprint(user_management.bp)
    
    # 注册办实事问题收集系统子系统
    from app.subsystems.problem_collection import bp as problem_collection_bp
    app.register_blueprint(problem_collection_bp, url_prefix='/problem-collection')
    
    return app
