from flask import Blueprint, render_template, redirect, url_for, flash, request
from flask_login import login_required, current_user
import json
import zipfile
import io
from datetime import datetime
from app import db
from app.subsystems.problem_collection.models.models import Rule, StatRule, Problem, ProblemField
from app.models.models import Department, Office, Section, User

bp = Blueprint('problem_collection_admin', __name__)

@bp.route('/admin/dashboard')
@login_required
def admin_dashboard():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    rules = Rule.query.order_by(Rule.order).all()
    stat_rules = StatRule.query.order_by(StatRule.order).all()
    
    return render_template('admin/dashboard.html', 
                         rules=rules,
                         stat_rules=stat_rules)

@bp.route('/admin/rule/add', methods=['POST'])
@login_required
def add_rule():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    field_name = request.form.get('field_name')
    field_type = request.form.get('field_type', 'text')
    allowed_values = request.form.get('allowed_values')
    is_required = request.form.get('is_required') == 'on'
    validation_pattern = request.form.get('validation_pattern')
    is_display_in_list = request.form.get('is_display_in_list') == 'on'
    
    # 获取最大order值
    max_order = db.session.query(db.func.max(Rule.order)).scalar() or 0
    
    rule = Rule(
        field_name=field_name,
        field_type=field_type,
        allowed_values=allowed_values,
        is_required=is_required,
        validation_pattern=validation_pattern,
        order=max_order + 1,
        is_display_in_list=is_display_in_list
    )
    
    db.session.add(rule)
    db.session.commit()
    
    flash('规则添加成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/rule/edit/<int:id>', methods=['GET', 'POST'])
@login_required
def edit_rule(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    rule = Rule.query.get_or_404(id)
    
    if request.method == 'POST':
        rule.field_name = request.form.get('field_name')
        rule.field_type = request.form.get('field_type', 'text')
        rule.allowed_values = request.form.get('allowed_values')
        rule.is_required = request.form.get('is_required') == 'on'
        rule.validation_pattern = request.form.get('validation_pattern')
        rule.is_display_in_list = request.form.get('is_display_in_list') == 'on'
        
        db.session.commit()
        flash('规则编辑成功')
        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
    
    return render_template('admin/edit_rule.html', rule=rule)

@bp.route('/admin/rule/up/<int:id>')
@login_required
def rule_up(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    rule = Rule.query.get_or_404(id)
    prev_rule = Rule.query.filter(Rule.order< rule.order).order_by(Rule.order.desc()).first()
    
    if prev_rule:
        rule.order, prev_rule.order = prev_rule.order, rule.order
        db.session.commit()
    
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/rule/down/<int:id>')
@login_required
def rule_down(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    rule = Rule.query.get_or_404(id)
    next_rule = Rule.query.filter(Rule.order >rule.order).order_by(Rule.order).first()
    
    if next_rule:
        rule.order, next_rule.order = next_rule.order, rule.order
        db.session.commit()
    
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/rule/delete/<int:id>')
@login_required
def delete_rule(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    rule = Rule.query.get_or_404(id)
    db.session.delete(rule)
    
    # 更新后续规则的order值
    Rule.query.filter(Rule.order > rule.order).update({Rule.order: Rule.order - 1})
    
    db.session.commit()
    flash('规则删除成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/stat/add', methods=['POST'])
@login_required
def add_stat_rule():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    name = request.form.get('name')
    field_name = request.form.get('field_name')
    chart_type = request.form.get('chart_type', 'bar')
    user_type = request.form.get('user_type', 'all')
    
    # 获取最大order值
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
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/stat/edit/<int:id>', methods=['GET', 'POST'])
@login_required
def edit_stat_rule(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    stat_rule = StatRule.query.get_or_404(id)
    rules = Rule.query.all()
    
    if request.method == 'POST':
        stat_rule.name = request.form.get('name')
        stat_rule.field_name = request.form.get('field_name')
        stat_rule.chart_type = request.form.get('chart_type', 'bar')
        stat_rule.user_type = request.form.get('user_type', 'all')
        stat_rule.is_active = request.form.get('is_active') == 'on'
        
        db.session.commit()
        flash('统计规则编辑成功')
        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
    
    return render_template('admin/edit_stat_rule.html', stat_rule=stat_rule, rules=rules)

@bp.route('/admin/stat/delete/<int:id>')
@login_required
def delete_stat_rule(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    stat_rule = StatRule.query.get_or_404(id)
    db.session.delete(stat_rule)
    
    # 更新后续规则的order值
    StatRule.query.filter(StatRule.order > stat_rule.order).update({StatRule.order: StatRule.order - 1})
    
    db.session.commit()
    flash('统计规则删除成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/stat/up/<int:id>')
@login_required
def stat_up(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    stat_rule = StatRule.query.get_or_404(id)
    prev_rule = StatRule.query.filter(StatRule.order< stat_rule.order).order_by(StatRule.order.desc()).first()
    
    if prev_rule:
        stat_rule.order, prev_rule.order = prev_rule.order, stat_rule.order
        db.session.commit()
    
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/stat/down/<int:id>')
@login_required
def stat_down(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    stat_rule = StatRule.query.get_or_404(id)
    next_rule = StatRule.query.filter(StatRule.order >stat_rule.order).order_by(StatRule.order).first()
    
    if next_rule:
        stat_rule.order, next_rule.order = next_rule.order, stat_rule.order
        db.session.commit()
    
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/add-department', methods=['POST'])
@login_required
def add_department():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    name = request.form.get('name')
    
    if Department.query.filter_by(name=name).first():
        flash('部门名称已存在')
        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
    
    department = Department(name=name)
    db.session.add(department)
    db.session.commit()
    
    flash('部门添加成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/delete-department/<int:id>')
@login_required
def delete_department(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    department = Department.query.get_or_404(id)
    
    if department.offices.count() > 0:
        flash('该部门下还有支部，无法删除')
        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
    
    db.session.delete(department)
    db.session.commit()
    
    flash('部门删除成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/add-office', methods=['POST'])
@login_required
def add_office():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    name = request.form.get('name')
    department_id = request.form.get('department_id')
    
    if Office.query.filter_by(name=name).first():
        flash('支部名称已存在')
        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
    
    office = Office(name=name, department_id=department_id)
    db.session.add(office)
    db.session.commit()
    
    flash('支部添加成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/delete-office/<int:id>')
@login_required
def delete_office(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    office = Office.query.get_or_404(id)
    
    if office.sections.count() > 0:
        flash('该支部下还有科室，无法删除')
        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
    
    db.session.delete(office)
    db.session.commit()
    
    flash('支部删除成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/add-section', methods=['POST'])
@login_required
def add_section():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    name = request.form.get('name')
    office_id = request.form.get('office_id')
    
    if Section.query.filter_by(name=name).first():
        flash('科室名称已存在')
        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
    
    section = Section(name=name, office_id=office_id)
    db.session.add(section)
    db.session.commit()
    
    flash('科室添加成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/delete-section/<int:id>')
@login_required
def delete_section(id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    section = Section.query.get_or_404(id)
    
    db.session.delete(section)
    db.session.commit()
    
    flash('科室删除成功')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))

@bp.route('/admin/export_data')
@login_required
def export_data():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    data = {
        'export_time': datetime.now().isoformat(),
        'departments': [{'id': d.id, 'name': d.name} for d in Department.query.all()],
        'offices': [{'id': o.id, 'name': o.name, 'department_id': o.department_id} for o in Office.query.all()],
        'sections': [{'id': s.id, 'name': s.name, 'office_id': s.office_id} for s in Section.query.all()],
        'users': [{'id': u.id, 'username': u.username, 'password_hash': u.password_hash, 'department_id': u.department_id, 'office_id': u.office_id, 'section_id': u.section_id, 'role': u.role} for u in User.query.all()],
        'rules': [{'id': r.id, 'field_name': r.field_name, 'field_type': r.field_type, 'allowed_values': r.allowed_values, 'is_required': r.is_required, 'validation_pattern': r.validation_pattern, 'order': r.order, 'is_display_in_list': r.is_display_in_list} for r in Rule.query.all()],
        'stat_rules': [{'id': sr.id, 'name': sr.name, 'field_name': sr.field_name, 'chart_type': sr.chart_type, 'user_type': sr.user_type, 'is_active': sr.is_active, 'order': sr.order} for sr in StatRule.query.all()],
        'problems': [],
        'problem_fields': []
    }
    
    for problem in Problem.query.all():
        data['problems'].append({
            'id': problem.id,
            'office_id': problem.office_id,
            'section_id': problem.section_id,
            'created_at': problem.created_at.isoformat() if problem.created_at else None
        })
        for field in problem.fields:
            data['problem_fields'].append({
                'id': field.id,
                'problem_id': field.problem_id,
                'field_name': field.field_name,
                'field_value': field.field_value
            })
    
    zip_buffer = io.BytesIO()
    with zipfile.ZipFile(zip_buffer, 'w', zipfile.ZIP_DEFLATED) as zip_file:
        zip_file.writestr('data.json', json.dumps(data, ensure_ascii=False, indent=2))
        
        readme_content = f"""数据备份文件
导出时间: {datetime.now().strftime('%Y-%m-%d %H:%M:%S')}
版本: 1.0
"""
        zip_file.writestr('README.txt', readme_content)
    
    zip_buffer.seek(0)
    
    from flask import send_file
    filename = f'data_backup_{datetime.now().strftime("%Y%m%d_%H%M%S")}.zip'
    return send_file(zip_buffer, mimetype='application/zip', as_attachment=True, download_name=filename)

@bp.route('/admin/import_data', methods=['GET', 'POST'])
@login_required
def import_data():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    if request.method == 'POST':
        if 'file' not in request.files:
            flash('请选择文件')
            return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
        
        file = request.files['file']
        if file.filename == '':
            flash('请选择文件')
            return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
        
        if file and file.filename.endswith('.zip'):
            try:
                zip_buffer = io.BytesIO(file.read())
                with zipfile.ZipFile(zip_buffer, 'r') as zip_file:
                    if 'data.json' not in zip_file.namelist():
                        flash('无效的备份文件，缺少data.json')
                        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
                    
                    data = json.loads(zip_file.read('data.json').decode('utf-8'))
                    
                    try:
                        ProblemField.query.delete()
                        Problem.query.delete()
                        StatRule.query.delete()
                        Rule.query.delete()
                        User.query.filter(User.role != 'admin').delete()
                        Section.query.delete()
                        Office.query.delete()
                        Department.query.delete()
                        
                        dept_map = {}
                        for dept_data in data['departments']:
                            dept = Department(name=dept_data['name'])
                            db.session.add(dept)
                            db.session.flush()
                            dept_map[dept_data['id']] = dept.id
                        
                        office_map = {}
                        for office_data in data['offices']:
                            office = Office(name=office_data['name'], department_id=dept_map[office_data['department_id']])
                            db.session.add(office)
                            db.session.flush()
                            office_map[office_data['id']] = office.id
                        
                        section_map = {}
                        for section_data in data['sections']:
                            section = Section(name=section_data['name'], office_id=office_map[section_data['office_id']])
                            db.session.add(section)
                            db.session.flush()
                            section_map[section_data['id']] = section.id
                        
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
                        
                        for rule_data in data['rules']:
                            rule = Rule(
                                field_name=rule_data['field_name'],
                                field_type=rule_data['field_type'],
                                allowed_values=rule_data['allowed_values'],
                                is_required=rule_data['is_required'],
                                validation_pattern=rule_data['validation_pattern'],
                                order=rule_data['order'],
                                is_display_in_list=rule_data['is_display_in_list']
                            )
                            db.session.add(rule)
                        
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
                        
                        problem_map = {}
                        for problem_data in data['problems']:
                            problem = Problem(
                                office_id=problem_data['office_id'],
                                section_id=section_map.get(problem_data['section_id']),
                                created_at=datetime.fromisoformat(problem_data['created_at']) if problem_data['created_at'] else datetime.now()
                            )
                            db.session.add(problem)
                            db.session.flush()
                            problem_map[problem_data['id']] = problem.id
                        
                        for field_data in data['problem_fields']:
                            field = ProblemField(
                                problem_id=problem_map[field_data['problem_id']],
                                field_name=field_data['field_name'],
                                field_value=field_data['field_value']
                            )
                            db.session.add(field)
                        
                        db.session.commit()
                        flash('数据导入成功')
                        
                    except Exception as e:
                        db.session.rollback()
                        flash(f'数据导入失败: {str(e)}')
                
            except Exception as e:
                flash(f'文件处理失败: {str(e)}')
    
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))


@bp.route('/admin/reset_password/<int:user_id>')
@login_required
def reset_password(user_id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('problem_collection.index'))
    
    user = User.query.get_or_404(user_id)
    
    if user.role == 'admin':
        flash('不能重置管理员密码')
        return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
    
    # 重置密码为123456
    user.set_password('123456')
    db.session.commit()
    
    flash(f'用户 {user.username} 的密码已重置为123456')
    return redirect(url_for('problem_collection.problem_collection_admin.admin_dashboard'))
