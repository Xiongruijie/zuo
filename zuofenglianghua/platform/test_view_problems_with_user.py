from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField
from app.models.models import Office, Section, User
from flask import request
from flask_login import login_user

app = create_app()

with app.app_context():
    print("测试问题清单页面（模拟用户访问）...")
    
    # 获取用户
    admin_user = User.query.filter_by(role='admin').first()
    if not admin_user:
        print("未找到admin用户")
        exit(1)
    
    # 模拟登录
    login_user(admin_user)
    
    # 模拟请求上下文
    from flask.testing import FlaskClient
    client = app.test_client()
    
    # 获取问题清单页面
    response = client.get('/problem_collection/view_problems')
    
    print(f"页面状态码: {response.status_code}")
    
    # 解析响应内容
    content = response.data.decode('utf-8')
    
    # 检查是否包含规则信息
    if '规则总数' in content:
        print("调试信息已显示")
    else:
        print("调试信息未显示")
    
    # 检查是否包含表头
    if '问题类型' in content:
        print("表头包含问题类型")
    else:
        print("表头不包含问题类型")
        
    if '问题描述' in content:
        print("表头包含问题描述")
    else:
        print("表头不包含问题描述")
        
    if '解决进展' in content:
        print("表头包含解决进展")
    else:
        print("表头不包含解决进展")
    
    # 检查是否包含数据
    if '民生需求' in content:
        print("页面包含问题数据")
    else:
        print("页面不包含问题数据")
