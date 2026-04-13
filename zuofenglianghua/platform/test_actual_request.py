from app import create_app, db
from app.models.models import User, Section, Office
from flask import Flask, request, session

# 创建应用实例
app = create_app()

with app.app_context():
    print("测试实际请求处理...")
    
    # 获取admin用户
    admin_user = User.query.filter_by(username='admin').first()
    
    if admin_user:
        print(f"\n模拟admin用户登录...")
        
        # 模拟登录状态
        with app.test_request_context():
            from flask_login import login_user
            login_user(admin_user)
            
            # 模拟GET请求 - 查看录入问题页面
            print("\n模拟GET请求 - 查看录入问题页面")
            from app.subsystems.problem_collection.views.main import add_problem
            response = add_problem()
            print(f"GET请求响应类型: {type(response)}")
            
            # 模拟POST请求 - 提交表单
            print("\n模拟POST请求 - 提交表单")
            
            # 获取一个有效的科室ID
            section = Section.query.first()
            if section:
                print(f"使用科室: {section.name} (ID: {section.id})")
                
                # 模拟表单数据
                form_data = {
                    'section': str(section.id),
                    '反馈人': '测试用户',
                    '问题类型': '民生需求',
                    '问题来源': '座谈会',
                    '收集日期': '2026-03-24',
                    '问题描述': '测试问题描述',
                    '解决方案': '测试解决方案',
                    '责任人': '测试责任人',
                    '解决进展': '待解决'
                }
                
                # 创建测试请求上下文
                with app.test_request_context('/problem_collection/add_problem', method='POST', data=form_data):
                    # 获取视图函数的响应
                    response = add_problem()
                    print(f"POST请求响应类型: {type(response)}")
                    
                    # 检查是否重定向（成功）或渲染模板（失败）
                    if hasattr(response, 'status_code'):
                        print(f"响应状态码: {response.status_code}")
                    else:
                        print("响应是一个模板渲染")
                        
            else:
                print("❌ 没有找到科室数据")
    
    print("\n测试完成！")
