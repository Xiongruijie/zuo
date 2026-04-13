from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, Problem, ProblemField
from flask import render_template_string

app = create_app()

with app.app_context():
    print("测试最终修复后的模板渲染...")
    
    # 获取所有规则
    rules = Rule.query.order_by(Rule.order).all()
    
    # 获取所有问题
    problems = Problem.query.all()
    
    # 预处理问题数据，创建字段字典
    problem_data = []
    for problem in problems:
        fields = ProblemField.query.filter_by(problem_id=problem.id).all()
        field_dict = {field.field_name: field.field_value for field in fields}
        problem_data.append({
            'id': problem.id,
            'office': problem.office.name if problem.office else '无',
            'fields': field_dict
        })
    
    # 最终修复后的模板内容
    template_content = '''<!DOCTYPE html>
<html>
<head>
    <title>测试模板</title>
</head>
<body>
    <h1>测试问题清单</h1>
    
    <!-- 调试信息 -->
    <div>
        <p>规则总数: {{ rules|length }}</p>
        <p>需要显示的规则:</p>
        <ul>
            {% for rule in rules %}
                {% if rule.is_display_in_list %}
                    <li>{{ rule.field_name }}</li>
                {% endif %}
            {% endfor %}
        </ul>
    </div>
    
    <!-- 问题表格 -->
    <table border="1">
        <thead>
            <tr>
                <th>序号</th>
                <th>反馈支部</th>
                {% for rule in rules %}
                    {% if rule.is_display_in_list %}
                        <th>{{ rule.field_name }}</th>
                    {% endif %}
                {% endfor %}
                <th>操作</th>
            </tr>
        </thead>
        <tbody>
            {% for problem in problem_data %}
            <tr>
                <td>{{ loop.index }}</td>
                <td>{{ problem.office }}</td>
                {% for rule in rules %}
                    {% if rule.is_display_in_list %}
                        <td>{{ problem.fields.get(rule.field_name, '') }}</td>
                    {% endif %}
                {% endfor %}
                <td>
                    <a href="#">编辑</a> | <a href="#">删除</a>
                </td>
            </tr>
            {% endfor %}
        </tbody>
    </table>
</body>
</html>'''
    
    # 渲染模板
    rendered_html = render_template_string(template_content, rules=rules, problem_data=problem_data)
    
    # 打印渲染结果
    print("\n渲染结果:")
    print(rendered_html)
