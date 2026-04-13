from flask import Blueprint, render_template, redirect, url_for, flash, request, send_file
from flask_login import login_required, current_user
from app.models.models import Department, Office, Section, User, Rule, StatRule, Problem, ProblemField
from app import db
import json
import datetime
import io
import zipfile

bp = Blueprint('admin', __name__)

@bp.route('/admin')
@login_required
def admin_dashboard():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    departments = Department.query.all()
    offices = Office.query.all()
    sections = Section.query.all()
    rules = Rule.query.order_by(Rule.order).all()
    stat_rules = StatRule.query.order_by(StatRule.order).all()
    users = User.query.all()
    
    return render_template('admin/dashboard.html', 
                         departments=departments, 
                         offices=offices,
                         sections=sections,
                         rules=rules,
                         stat_rules=stat_rules,
                         users=users)

@bp.route('/admin/department/add', methods=['POST'])
@login_required
def add_department():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    name = request.form['name']
    username = request.form['username']
    department = Department(name=name)
    db.session.add(department)
    db.session.flush()
    
    # 自动创建部门管理员用户
    user = User(username=username, department_id=department.id, role='department')
    user.set_password('123456')  # 默认密码
    db.session.add(user)
    
    db.session.commit()
    flash('部门添加成功，默认用户已创建（用户名：{}，密码：123456）'.format(username))
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/office/add', methods=['POST'])
@login_required
def add_office():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    name = request.form['name']
    username = request.form['username']
    department_id = request.form['department_id']
    office = Office(name=name, department_id=department_id)
    db.session.add(office)
    db.session.flush()
    
    # 自动创建支部用户
    user = User(username=username, department_id=department_id, office_id=office.id, role='office')
    user.set_password('123456')  # 默认密码
    db.session.add(user)
    
    db.session.commit()
    flash('支部添加成功，默认用户已创建（用户名：{}，密码：123456）'.format(username))
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/department/delete/<int:id>')
@login_required
def delete_department(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    department = Department.query.get_or_404(id)
    
    # 删除部门相关的用户
    users = User.query.filter_by(department_id=id).all()
    for user in users:
        db.session.delete(user)
    
    db.session.delete(department)
    db.session.commit()
    flash('部门删除成功')
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/office/delete/<int:id>')
@login_required
def delete_office(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    office = Office.query.get_or_404(id)
    
    # 检查是否有科室
    section_count = Section.query.filter_by(office_id=id).count()
    if section_count > 0:
        flash(f'无法删除支部 {office.name}，该支部还有 {section_count} 个科室')
        return redirect(url_for('admin.admin_dashboard'))
    
    # 删除支部相关的用户
    users = User.query.filter_by(office_id=id, role='office').all()
    for user in users:
        db.session.delete(user)
    
    db.session.delete(office)
    db.session.commit()
    flash('支部删除成功')
    return redirect(url_for('admin.admin_dashboard'))


@bp.route('/admin/section/add', methods=['POST'])
@login_required
def add_section():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    name = request.form['name']
    username = request.form['username']
    office_id = request.form['office_id']
    
    # 获取部门ID
    office = Office.query.get_or_404(office_id)
    department_id = office.department_id
    
    section = Section(name=name, office_id=office_id)
    db.session.add(section)
    db.session.flush()
    
    # 自动创建科室用户
    user = User(username=username, department_id=department_id, office_id=office_id, section_id=section.id, role='section')
    user.set_password('123456')  # 默认密码
    db.session.add(user)
    
    db.session.commit()
    flash('科室添加成功，默认用户已创建（用户名：{}，密码：123456）'.format(username))
    return redirect(url_for('admin.admin_dashboard'))


@bp.route('/admin/section/delete/<int:id>')
@login_required
def delete_section(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    section = Section.query.get_or_404(id)
    
    # 检查是否有问题数据
    from app.models.models import Problem
    problem_count = Problem.query.filter_by(section_id=id).count()
    if problem_count > 0:
        flash(f'无法删除科室 {section.name}，该科室还有 {problem_count} 个问题')
        return redirect(url_for('admin.admin_dashboard'))
    
    # 删除科室相关的用户
    users = User.query.filter_by(section_id=id, role='section').all()
    for user in users:
        db.session.delete(user)
    
    db.session.delete(section)
    db.session.commit()
    flash('科室删除成功')
    return redirect(url_for('admin.admin_dashboard'))





@bp.route('/admin/rule/add', methods=['POST'])
@login_required
def add_rule():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    field_name = request.form['field_name']
    field_type = request.form['field_type']
    allowed_values = request.form.get('allowed_values')
    is_required = 'is_required' in request.form
    is_display_in_list = 'is_display_in_list' in request.form
    validation_pattern = request.form.get('validation_pattern')
    
    # 获取当前最大的order值，新规则添加到最后
    max_order = db.session.query(db.func.max(Rule.order)).scalar() or 0
    
    rule = Rule(
        field_name=field_name,
        field_type=field_type,
        allowed_values=allowed_values,
        is_required=is_required,
        is_display_in_list=is_display_in_list,
        validation_pattern=validation_pattern,
        order=max_order + 1
    )
    db.session.add(rule)
    db.session.commit()
    flash('规则添加成功')
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/rule/edit/<int:id>', methods=['GET', 'POST'])
@login_required
def edit_rule(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    rule = Rule.query.get_or_404(id)
    
    if request.method == 'POST':
        rule.field_name = request.form['field_name']
        rule.allowed_values = request.form.get('allowed_values')
        rule.is_required = 'is_required' in request.form
        rule.is_display_in_list = 'is_display_in_list' in request.form
        rule.validation_pattern = request.form.get('validation_pattern')
        
        db.session.commit()
        flash('规则修改成功')
        return redirect(url_for('admin.admin_dashboard'))
    
    return render_template('admin/edit_rule.html', rule=rule)

@bp.route('/admin/rule/up/<int:id>')
@login_required
def rule_up(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    rule = Rule.query.get_or_404(id)
    prev_rule = Rule.query.filter(Rule.order < rule.order).order_by(Rule.order.desc()).first()
    
    if prev_rule:
        rule.order, prev_rule.order = prev_rule.order, rule.order
        db.session.commit()
        flash('规则排序成功')
    
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/rule/down/<int:id>')
@login_required
def rule_down(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    rule = Rule.query.get_or_404(id)
    next_rule = Rule.query.filter(Rule.order > rule.order).order_by(Rule.order.asc()).first()
    
    if next_rule:
        rule.order, next_rule.order = next_rule.order, rule.order
        db.session.commit()
        flash('规则排序成功')
    
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/rule/delete/<int:id>')
@login_required
def delete_rule(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    rule = Rule.query.get_or_404(id)
    db.session.delete(rule)
    db.session.commit()
    flash('规则删除成功')
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/stat/add', methods=['POST'])
@login_required
def add_stat_rule():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    name = request.form['name']
    field_name = request.form['field_name']
    chart_type = request.form['chart_type']
    user_type = request.form['user_type']
    
    # 获取当前最大的order值，新规则添加到最后
    max_order = db.session.query(db.func.max(StatRule.order)).scalar() or 0
    
    stat_rule = StatRule(
        name=name,
        field_name=field_name,
        chart_type=chart_type,
        user_type=user_type,
        order=max_order + 1
    )
    db.session.add(stat_rule)
    db.session.commit()
    flash('统计规则添加成功')
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/stat/edit/<int:id>', methods=['GET', 'POST'])
@login_required
def edit_stat_rule(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    stat_rule = StatRule.query.get_or_404(id)
    
    if request.method == 'POST':
        stat_rule.name = request.form['name']
        stat_rule.field_name = request.form['field_name']
        stat_rule.chart_type = request.form['chart_type']
        stat_rule.user_type = request.form['user_type']
        stat_rule.is_active = 'is_active' in request.form
        
        db.session.commit()
        flash('统计规则修改成功')
        return redirect(url_for('admin.admin_dashboard'))
    
    rules = Rule.query.filter_by(field_type='select').all()
    return render_template('admin/edit_stat_rule.html', stat_rule=stat_rule, rules=rules)

@bp.route('/admin/stat/delete/<int:id>')
@login_required
def delete_stat_rule(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    stat_rule = StatRule.query.get_or_404(id)
    db.session.delete(stat_rule)
    db.session.commit()
    flash('统计规则删除成功')
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/stat/up/<int:id>')
@login_required
def stat_rule_up(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    stat_rule = StatRule.query.get_or_404(id)
    prev_rule = StatRule.query.filter(StatRule.order < stat_rule.order).order_by(StatRule.order.desc()).first()
    
    if prev_rule:
        stat_rule.order, prev_rule.order = prev_rule.order, stat_rule.order
        db.session.commit()
        flash('统计规则排序成功')
    
    return redirect(url_for('admin.admin_dashboard'))

@bp.route('/admin/stat/down/<int:id>')
@login_required
def stat_rule_down(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    stat_rule = StatRule.query.get_or_404(id)
    next_rule = StatRule.query.filter(StatRule.order > stat_rule.order).order_by(StatRule.order.asc()).first()
    
    if next_rule:
        stat_rule.order, next_rule.order = next_rule.order, stat_rule.order
        db.session.commit()
        flash('统计规则排序成功')
    
    return redirect(url_for('admin.admin_dashboard'))


@bp.route('/admin/user/edit/<int:id>', methods=['GET', 'POST'])
@login_required
def edit_user(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    user = User.query.get_or_404(id)
    
    # 不允许编辑管理员账户
    if user.role == 'admin':
        flash('不能编辑管理员账户')
        return redirect(url_for('admin.admin_dashboard'))
    
    departments = Department.query.all()
    offices = Office.query.all()
    sections = Section.query.all()
    
    if request.method == 'POST':
        # 更新用户名
        new_username = request.form['username']
        if new_username != user.username:
            # 检查用户名是否已存在
            existing_user = User.query.filter_by(username=new_username).first()
            if existing_user:
                flash('用户名已存在')
                return render_template('admin/edit_user.html', user=user, departments=departments, offices=offices, sections=sections)
            user.username = new_username
        
        # 更新密码（如果提供了新密码）
        new_password = request.form.get('password')
        if new_password:
            user.set_password(new_password)
        
        db.session.commit()
        flash(f'用户 {user.username} 编辑成功')
        return redirect(url_for('admin.admin_dashboard'))
    
    return render_template('admin/edit_user.html', user=user, departments=departments, offices=offices, sections=sections)


@bp.route('/admin/export_data')
@login_required
def export_data():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    # 收集所有数据
    data = {
        'export_time': datetime.datetime.now().isoformat(),
        'departments': [{'id': d.id, 'name': d.name} for d in Department.query.all()],
        'offices': [{'id': o.id, 'name': o.name, 'department_id': o.department_id} for o in Office.query.all()],
        'sections': [{'id': s.id, 'name': s.name, 'office_id': s.office_id} for s in Section.query.all()],
        'users': [{'id': u.id, 'username': u.username, 'password_hash': u.password_hash, 'department_id': u.department_id, 'office_id': u.office_id, 'section_id': u.section_id, 'role': u.role} for u in User.query.all()],
        'rules': [{'id': r.id, 'field_name': r.field_name, 'field_type': r.field_type, 'allowed_values': r.allowed_values, 'is_required': r.is_required, 'validation_pattern': r.validation_pattern, 'order': r.order} for r in Rule.query.all()],
        'stat_rules': [{'id': sr.id, 'name': sr.name, 'field_name': sr.field_name, 'chart_type': sr.chart_type, 'user_type': sr.user_type, 'is_active': sr.is_active, 'order': sr.order} for sr in StatRule.query.all()],
        'problems': [],
        'problem_fields': []
    }
    
    # 收集问题数据
    for problem in Problem.query.all():
        data['problems'].append({
            'id': problem.id,
            'section_id': problem.section_id,
            'created_at': problem.created_at.isoformat() if problem.created_at else None
        })
        # 收集问题字段数据
        for field in problem.fields:
            data['problem_fields'].append({
                'id': field.id,
                'problem_id': field.problem_id,
                'field_name': field.field_name,
                'field_value': field.field_value
            })
    
    # 创建ZIP文件
    zip_buffer = io.BytesIO()
    with zipfile.ZipFile(zip_buffer, 'w', zipfile.ZIP_DEFLATED) as zip_file:
        # 写入数据文件
        zip_file.writestr('data.json', json.dumps(data, ensure_ascii=False, indent=2))
        
        # 添加README文件
        readme_content = f"""数据备份文件
导出时间: {datetime.datetime.now().strftime('%Y-%m-%d %H:%M:%S')}
版本: 1.0
"""
        zip_file.writestr('README.txt', readme_content)
    
    zip_buffer.seek(0)
    
    # 返回下载文件
    filename = f'data_backup_{datetime.datetime.now().strftime("%Y%m%d_%H%M%S")}.zip'
    return send_file(zip_buffer, mimetype='application/zip', as_attachment=True, download_name=filename)


@bp.route('/admin/import_data', methods=['GET', 'POST'])
@login_required
def import_data():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    if request.method == 'POST':
        if 'file' not in request.files:
            flash('请选择文件')
            return redirect(url_for('admin.admin_dashboard'))
        
        file = request.files['file']
        if file.filename == '':
            flash('请选择文件')
            return redirect(url_for('admin.admin_dashboard'))
        
        if file and file.filename.endswith('.zip'):
            try:
                # 读取ZIP文件
                zip_buffer = io.BytesIO(file.read())
                with zipfile.ZipFile(zip_buffer, 'r') as zip_file:
                    if 'data.json' not in zip_file.namelist():
                        flash('无效的备份文件，缺少data.json')
                        return redirect(url_for('admin.admin_dashboard'))
                    
                    # 读取数据
                    data = json.loads(zip_file.read('data.json').decode('utf-8'))
                    
                    try:
                        # 清空现有数据（按顺序删除，避免外键约束）
                        ProblemField.query.delete()
                        Problem.query.delete()
                        StatRule.query.delete()
                        Rule.query.delete()
                        User.query.filter(User.role != 'admin').delete()
                        Section.query.delete()
                        Office.query.delete()
                        Department.query.delete()
                        
                        # 导入部门数据
                        dept_map = {}
                        for dept_data in data['departments']:
                            dept = Department(name=dept_data['name'])
                            db.session.add(dept)
                            db.session.flush()
                            dept_map[dept_data['id']] = dept.id
                        
                        # 导入支部数据
                        office_map = {}
                        for office_data in data['offices']:
                            office = Office(name=office_data['name'], department_id=dept_map[office_data['department_id']])
                            db.session.add(office)
                            db.session.flush()
                            office_map[office_data['id']] = office.id
                        
                        # 导入科室数据
                        section_map = {}
                        for section_data in data['sections']:
                            section = Section(name=section_data['name'], office_id=office_map[section_data['office_id']])
                            db.session.add(section)
                            db.session.flush()
                            section_map[section_data['id']] = section.id
                        
                        # 导入用户数据（保留管理员账户）
                        for user_data in data['users']:
                            if user_data['role'] != 'admin':
                                user = User(
                                    username=user_data['username'],
                                    password_hash=user_data['password_hash'],
                                    department_id=dept_map.get(user_data['department_id']) if user_data['department_id'] else None,
                                    office_id=office_map.get(user_data['office_id']) if user_data['office_id'] else None,
                                    section_id=section_map.get(user_data['section_id']) if user_data['section_id'] else None,
                                    role=user_data['role']
                                )
                                db.session.add(user)
                        
                        # 导入规则数据
                        for rule_data in data['rules']:
                            rule = Rule(
                                field_name=rule_data['field_name'],
                                field_type=rule_data['field_type'],
                                allowed_values=rule_data['allowed_values'],
                                is_required=rule_data['is_required'],
                                validation_pattern=rule_data['validation_pattern'],
                                order=rule_data['order']
                            )
                            db.session.add(rule)
                        
                        # 导入统计规则数据
                        for stat_rule_data in data['stat_rules']:
                            stat_rule = StatRule(
                                name=stat_rule_data['name'],
                                field_name=stat_rule_data['field_name'],
                                chart_type=stat_rule_data['chart_type'],
                                user_type=stat_rule_data['user_type'],
                                is_active=stat_rule_data['is_active'],
                                order=stat_rule_data['order']
                            )
                            db.session.add(stat_rule)
                        
                        # 导入问题数据
                        problem_map = {}
                        for problem_data in data['problems']:
                            # 根据section_id查找对应的office_id
                            section_id = section_map[problem_data['section_id']]
                            section = Section.query.get(section_id)
                            office_id = section.office_id if section else None
                            
                            problem = Problem(
                                office_id=office_id,
                                section_id=section_id,
                                created_at=datetime.datetime.fromisoformat(problem_data['created_at']) if problem_data['created_at'] else datetime.datetime.now()
                            )
                            db.session.add(problem)
                            db.session.flush()
                            problem_map[problem_data['id']] = problem.id
                        
                        # 导入问题字段数据
                        for field_data in data['problem_fields']:
                            field = ProblemField(
                                problem_id=problem_map[field_data['problem_id']],
                                field_name=field_data['field_name'],
                                field_value=field_data['field_value']
                            )
                            db.session.add(field)
                        
                        # 提交事务
                        db.session.commit()
                        flash('数据导入成功')
                        
                    except Exception as e:
                        db.session.rollback()
                        flash(f'数据导入失败: {str(e)}')
                    
            except Exception as e:
                flash(f'文件处理失败: {str(e)}')
        
        else:
            flash('请上传ZIP格式的备份文件')
    
    return redirect(url_for('admin.admin_dashboard'))


@bp.route('/admin/user/delete/<int:id>')
@login_required
def delete_user(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('main.index'))
    
    user = User.query.get_or_404(id)
    
    # 不允许删除管理员账户
    if user.role == 'admin':
        flash('不能删除管理员账户')
        return redirect(url_for('admin.admin_dashboard'))
    
    # 检查用户是否有相关数据
    if user.role == 'department':
        # 检查是否有属于该部门的支部
        office_count = Office.query.filter_by(department_id=user.department_id).count()
        if office_count > 0:
            flash(f'无法删除用户 {user.username}，该用户所属部门还有 {office_count} 个支部')
            return redirect(url_for('admin.admin_dashboard'))
        
        # 检查是否有属于该部门的问题
        problem_count = Problem.query.join(Section).join(Office).filter(Office.department_id == user.department_id).count()
        if problem_count > 0:
            flash(f'无法删除用户 {user.username}，该用户所属部门还有 {problem_count} 个问题')
            return redirect(url_for('admin.admin_dashboard'))
    
    elif user.role == 'office':
        # 检查是否有属于该支部的科室
        section_count = Section.query.filter_by(office_id=user.office_id).count()
        if section_count > 0:
            flash(f'无法删除用户 {user.username}，该用户所属支部还有 {section_count} 个科室')
            return redirect(url_for('admin.admin_dashboard'))
        
        # 检查是否有属于该支部的问题
        problem_count = Problem.query.join(Section).filter(Section.office_id == user.office_id).count()
        if problem_count > 0:
            flash(f'无法删除用户 {user.username}，该用户所属支部还有 {problem_count} 个问题')
            return redirect(url_for('admin.admin_dashboard'))
    
    elif user.role == 'section':
        # 检查是否有属于该科室的问题
        problem_count = Problem.query.filter_by(section_id=user.section_id).count()
        if problem_count > 0:
            flash(f'无法删除用户 {user.username}，该用户所属科室还有 {problem_count} 个问题')
            return redirect(url_for('admin.admin_dashboard'))
    
    # 删除用户
    db.session.delete(user)
    db.session.commit()
    
    flash(f'用户 {user.username} 删除成功')
    return redirect(url_for('admin.admin_dashboard'))