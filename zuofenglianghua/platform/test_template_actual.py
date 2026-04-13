from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField
from app.models.models import Office, Section, User
from flask import render_template_string

app = create_app()

with app.app_context():
    print("测试模板渲染...")
    
    # 获取所有规则
    rules = Rule.query.order_by(Rule.order).all()
    
    # 获取所有问题
    problems = Problem.query.all()
    
    # 读取模板内容
    with open('test_simple_template.html', 'r', encoding='utf-8') as f:
        template_content = f.read()
    
    # 渲染模板
    rendered_html = render_template_string(template_content, rules=rules, problems=problems)
    
    # 打印渲染结果
    print("\n渲染结果:")
    print(rendered_html)
