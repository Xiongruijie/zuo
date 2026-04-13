import requests
from app import create_app, db
from app.models.models import User

# 创建应用实例
app = create_app()

# 获取测试用户
with app.app_context():
    admin_user = User.query.filter_by(username='admin').first()
    if admin_user:
        print(f"测试用户：{admin_user.username}")
    else:
        print("未找到admin用户")
        exit(1)

# 测试登录
print("\n测试登录...")
login_url = "http://127.0.0.1:5000/login"
login_data = {
    'username': 'admin',
    'password': 'admin123'
}

session = requests.Session()
response = session.post(login_url, data=login_data)
print(f"登录状态码: {response.status_code}")

# 测试录入问题页面
print("\n测试录入问题页面...")
add_problem_url = "http://127.0.0.1:5000/problem_collection/add_problem"
response = session.get(add_problem_url)
print(f"页面状态码: {response.status_code}")

# 测试提交问题
print("\n测试提交问题...")
form_data = {
    'section': '1',  # 技术业务室
    '反馈人': '测试用户',
    '问题类型': '民生需求',
    '问题来源': '座谈会',
    '收集日期': '2026-03-24',
    '问题描述': '测试问题描述',
    '解决方案': '测试解决方案',
    '责任人': '测试责任人',
    '解决进展': '待解决'
}

response = session.post(add_problem_url, data=form_data)
print(f"提交状态码: {response.status_code}")
print(f"响应内容: {response.text}")

print("\n测试完成！")
