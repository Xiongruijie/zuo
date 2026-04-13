import os
basedir = os.path.abspath(os.path.dirname(__file__))

class Config:
    SECRET_KEY = os.environ.get('SECRET_KEY') or 'dev-key-for-development'
    SQLALCHEMY_DATABASE_URI = os.environ.get('DATABASE_URL') or \
        'sqlite:///' + os.path.join(basedir, '../instance/platform.db')
    SQLALCHEMY_TRACK_MODIFICATIONS = False
    UPLOAD_FOLDER = os.path.join(basedir, '../uploads')
    ALLOWED_EXTENSIONS = {'xlsx', 'zip'}

    # External systems
    STYLE_QUANT_SYSTEM_URL = os.environ.get('STYLE_QUANT_SYSTEM_URL') or 'http://127.0.0.1:8080/'
    STYLE_QUANT_SYSTEM_NAME = os.environ.get('STYLE_QUANT_SYSTEM_NAME') or '作风量化系统'
    
    # 系统配置
    PLATFORM_NAME = '技术保障部党总支部党建工作平台'
    PLATFORM_VERSION = '1.0.0'
