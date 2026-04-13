from flask import Blueprint, render_template, redirect, url_for, flash, request, send_file
from flask_login import login_required, current_user
from app.models.models import Problem, ProblemField, Office, Department, Section, Rule
from app import db
from datetime import datetime
import pandas as pd
import io

bp = Blueprint('main', __name__)

@bp.route('/')
@login_required
def index():
    from sqlalchemy import func
    from app.models.models import StatRule
    
    # 获取解决情况规则，动态获取状态类型
    solve_rule = Rule.query.filter_by(field_name='解决进展').first()
    solve_statuses = []
    if solve_rule and solve_rule.allowed_values:
        solve_statuses = [status.strip() for status in solve_rule.allowed_values.split(',')]
    else:
        # 默认状态
        solve_statuses = ['已解决', '处理中', '持续关注']
    
    # 根据用户角色过滤统计规则
    if current_user.role == 'admin':
        stat_rules = StatRule.query.filter_by(is_active=True).order_by(StatRule.order).all()
    elif current_user.role == 'department':
        stat_rules = StatRule.query.filter(StatRule.is_active == True).filter((StatRule.user_type == 'department') | (StatRule.user_type == 'all')).order_by(StatRule.order).all()
    elif current_user.role == 'office':
        stat_rules = StatRule.query.filter(StatRule.is_active == True).filter((StatRule.user_type == 'office') | (StatRule.user_type == 'all')).order_by(StatRule.order).all()
    else:
        stat_rules = StatRule.query.filter(StatRule.is_active == True).filter((StatRule.user_type == 'all')).order_by(StatRule.order).all()
    
    # 准备统计数据
    stats_data = []
    
    for stat_rule in stat_rules:
        if current_user.role == 'admin':
            if stat_rule.field_name == '反馈科室':
                # 科室统计
                stats = db.session.query(
                    Section.name.label('label'),
                    func.count(Problem.id).label('count')
                ).outerjoin(Problem).group_by(Section.name).all()
            else:
                # 动态字段统计
                stats = db.session.query(
                    ProblemField.field_value.label('label'),
                    func.count(ProblemField.id).label('count')
                ).join(Problem).filter(ProblemField.field_name == stat_rule.field_name).group_by(ProblemField.field_value).all()
        elif current_user.role == 'department':
            # 部门用户查看本部门所有科室的数据
            department_offices = Office.query.filter_by(department_id=current_user.department_id).all()
            office_ids = [office.id for office in department_offices]
            sections = Section.query.filter(Section.office_id.in_(office_ids)).all()
            section_ids = [section.id for section in sections]
            
            if stat_rule.field_name == '反馈科室':
                stats = db.session.query(
                    Section.name.label('label'),
                    func.count(Problem.id).label('count')
                ).outerjoin(Problem).filter(Section.office_id.in_(office_ids)).group_by(Section.name).all()
            else:
                stats = db.session.query(
                    ProblemField.field_value.label('label'),
                    func.count(ProblemField.id).label('count')
                ).join(Problem).filter(Problem.section_id.in_(section_ids)).filter(ProblemField.field_name == stat_rule.field_name).group_by(ProblemField.field_value).all()
        elif current_user.role == 'office':
            # 支部用户查看本支部所有科室的数据
            sections = Section.query.filter_by(office_id=current_user.office_id).all()
            section_ids = [section.id for section in sections]
            
            if stat_rule.field_name == '反馈科室':
                stats = db.session.query(
                    Section.name.label('label'),
                    func.count(Problem.id).label('count')
                ).outerjoin(Problem).filter(Section.office_id == current_user.office_id).group_by(Section.name).all()
            else:
                stats = db.session.query(
                    ProblemField.field_value.label('label'),
                    func.count(ProblemField.id).label('count')
                ).join(Problem).filter(Problem.section_id.in_(section_ids)).filter(ProblemField.field_name == stat_rule.field_name).group_by(ProblemField.field_value).all()
        else:
            # 科室用户只查看本科室的数据
            if stat_rule.field_name == '反馈科室':
                stats = db.session.query(
                    Section.name.label('label'),
                    func.count(Problem.id).label('count')
                ).outerjoin(Problem).filter(Problem.section_id == current_user.section_id).group_by(Section.name).all()
            else:
                stats = db.session.query(
                    ProblemField.field_value.label('label'),
                    func.count(ProblemField.id).label('count')
                ).join(Problem).filter(Problem.section_id == current_user.section_id).filter(ProblemField.field_name == stat_rule.field_name).group_by(ProblemField.field_value).all()
        
        # 转换数据格式
        labels = [stat.label for stat in stats]
        data = [stat.count for stat in stats]
        
        stats_data.append({
            'name': stat_rule.name,
            'chart_type': stat_rule.chart_type,
            'labels': labels,
            'data': data
        })
    
    # 添加问题状态统计
    status_stats = {}
    
    if current_user.role == 'admin':
        # 管理员统计所有问题
        status_stats = db.session.query(
            ProblemField.field_value.label('status'),
            func.count(ProblemField.id).label('count')
        ).join(Problem).filter(ProblemField.field_name == '解决进展').group_by(ProblemField.field_value).all()
        total_count = Problem.query.count()
    elif current_user.role == 'department':
        # 部门统计本部门问题
        department_offices = Office.query.filter_by(department_id=current_user.department_id).all()
        office_ids = [office.id for office in department_offices]
        sections = Section.query.filter(Section.office_id.in_(office_ids)).all()
        section_ids = [section.id for section in sections]
        status_stats = db.session.query(
            ProblemField.field_value.label('status'),
            func.count(ProblemField.id).label('count')
        ).join(Problem).filter(Problem.section_id.in_(section_ids)).filter(ProblemField.field_name == '解决进展').group_by(ProblemField.field_value).all()
        total_count = Problem.query.filter(Problem.section_id.in_(section_ids)).count()
    elif current_user.role == 'office':
        # 支部统计本支部问题
        sections = Section.query.filter_by(office_id=current_user.office_id).all()
        section_ids = [section.id for section in sections]
        status_stats = db.session.query(
            ProblemField.field_value.label('status'),
            func.count(ProblemField.id).label('count')
        ).join(Problem).filter(Problem.section_id.in_(section_ids)).filter(ProblemField.field_name == '解决进展').group_by(ProblemField.field_value).all()
        total_count = Problem.query.filter(Problem.section_id.in_(section_ids)).count()
    else:
        # 科室统计本科室问题
        status_stats = db.session.query(
            ProblemField.field_value.label('status'),
            func.count(ProblemField.id).label('count')
        ).join(Problem).filter(Problem.section_id == current_user.section_id).filter(ProblemField.field_name == '解决进展').group_by(ProblemField.field_value).all()
        total_count = Problem.query.filter_by(section_id=current_user.section_id).count()
    
    # 计算各状态数量和解决率
    status_count = {}
    for stat in status_stats:
        status_count[stat.status] = stat.count
    
    # 动态获取各状态数量
    status_counts = []
    solved_count = 0
    for status in solve_statuses:
        count = status_count.get(status, 0)
        status_counts.append({'name': status, 'count': count})
        if status == '已解决':
            solved_count = count
    
    # 计算解决率
    solve_rate = (solved_count / total_count * 100) if total_count > 0 else 0
    
    # 添加部门级别的科室对比统计（管理员、部门和支部用户）
    section_comparison = []
    if current_user.role == 'admin':
        # 管理员查看所有科室的对比
        sections = Section.query.all()
        for section in sections:
            # 统计本科室所属支部的问题
            section_total = Problem.query.filter_by(office_id=section.office_id).count()
            section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.office_id == section.office_id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
            section_solve_rate = (section_solved / section_total * 100) if section_total > 0 else 0
            
            section_comparison.append({
                'name': section.name,
                'office_name': section.office.name,
                'total': section_total,
                'solved': section_solved,
                'solve_rate': section_solve_rate
            })
    elif current_user.role == 'department':
        # 部门用户查看本部门所有科室的对比
        department_offices = Office.query.filter_by(department_id=current_user.department_id).all()
        office_ids = [office.id for office in department_offices]
        sections = Section.query.filter(Section.office_id.in_(office_ids)).all()
        for section in sections:
            # 统计本科室所属支部的问题
            section_total = Problem.query.filter_by(office_id=section.office_id).count()
            section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.office_id == section.office_id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
            section_solve_rate = (section_solved / section_total * 100) if section_total > 0 else 0
            
            section_comparison.append({
                'name': section.name,
                'office_name': section.office.name,
                'total': section_total,
                'solved': section_solved,
                'solve_rate': section_solve_rate
            })
    elif current_user.role == 'office':
        # 支部用户查看本支部所有科室的对比
        sections = Section.query.filter_by(office_id=current_user.office_id).all()
        for section in sections:
            # 统计本科室所属支部的问题
            section_total = Problem.query.filter_by(office_id=section.office_id).count()
            section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.office_id == section.office_id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
            section_solve_rate = (section_solved / section_total * 100) if section_total > 0 else 0
            
            section_comparison.append({
                'name': section.name,
                'office_name': section.office.name,
                'total': section_total,
                'solved': section_solved,
                'solve_rate': section_solve_rate
            })
    
    return render_template('main/statistics.html', 
                         stats_data=stats_data,
                         status_count=status_count,
                         status_counts=status_counts,
                         total_count=total_count,
                         solved_count=solved_count,
                         solve_rate=solve_rate,
                         section_comparison=section_comparison)

@bp.route('/problem/add', methods=['GET', 'POST'])
@login_required
def add_problem():
    if request.method == 'POST':
        # 创建问题记录
        problem = Problem(
            office_id=request.form['office_id']
        )
        
        # 为section角色用户设置section_id
        if current_user.role == 'section':
            problem.section_id = current_user.section_id
        
        db.session.add(problem)
        db.session.flush()
        
        # 处理动态字段
        rules = Rule.query.order_by(Rule.order).all()
        for rule in rules:
            field_value = request.form.get(rule.field_name)
            if field_value is not None:
                field = ProblemField(
                    problem_id=problem.id,
                    field_name=rule.field_name,
                    field_value=field_value
                )
                db.session.add(field)
        
        db.session.commit()
        flash('问题录入成功')
        return redirect(url_for('main.index'))
    
    # 根据用户角色获取可选择的支部
    if current_user.role == 'admin':
        offices = Office.query.all()
    elif current_user.role == 'department':
        offices = Office.query.filter_by(department_id=current_user.department_id).all()
    elif current_user.role == 'office':
        offices = [Office.query.get(current_user.office_id)]
    else:
        # 科室用户只能选择自己所在的支部
        user_section = Section.query.get(current_user.section_id)
        offices = [user_section.office] if user_section else []
    
    rules = Rule.query.order_by(Rule.order).all()
    return render_template('main/add_problem.html', offices=offices, rules=rules)

@bp.route('/problems')
@login_required
def view_problems():
    # 获取搜索参数
    search_query = request.args.get('search', '')
    search_field = request.args.get('search_field', 'all')
    
    # 基础查询
    if current_user.role == 'admin':
        query = Problem.query
    elif current_user.role == 'department':
        department_offices = Office.query.filter_by(department_id=current_user.department_id).all()
        office_ids = [office.id for office in department_offices]
        query = Problem.query.filter(Problem.office_id.in_(office_ids))
    elif current_user.role == 'office':
        query = Problem.query.filter_by(office_id=current_user.office_id)
    else:
        # 科室用户只能查看自己所属支部的问题
        user_section = Section.query.get(current_user.section_id)
        if user_section:
            query = Problem.query.filter_by(office_id=user_section.office_id)
        else:
            query = Problem.query.filter(Problem.id == 0)  # 空查询
    
    # 获取所有规则，用于条件筛选
    rules = Rule.query.order_by(Rule.order).all()
    
    # 应用条件筛选（下拉选择字段）
    filtered_problem_ids = None
    for rule in rules:
        if rule.field_type == 'select':
            filter_value = request.args.get(rule.field_name)
            if filter_value:
                field_problems = ProblemField.query.filter(
                    ProblemField.field_name == rule.field_name,
                    ProblemField.field_value == filter_value
                ).with_entities(ProblemField.problem_id).all()
                current_ids = [pid[0] for pid in field_problems]
                
                if filtered_problem_ids is None:
                    filtered_problem_ids = current_ids
                else:
                    # 取交集，同时满足所有筛选条件
                    filtered_problem_ids = list(set(filtered_problem_ids) & set(current_ids))
    
    # 如果有筛选条件，应用筛选
    if filtered_problem_ids is not None:
        if filtered_problem_ids:
            query = query.filter(Problem.id.in_(filtered_problem_ids))
        else:
            problems = []
    
    # 应用搜索过滤
    if search_query:
        if search_field == 'all':
            # 搜索所有字段
            search_results = []
            for problem in query.all():
                match = False
                # 搜索反馈支部
                if problem.office and search_query in problem.office.name:
                    match = True
                # 搜索动态字段
                if not match:
                    for field in problem.fields:
                        if search_query in field.field_value:
                            match = True
                            break
                if match:
                    search_results.append(problem)
            problems = search_results
        elif search_field == 'office':
            # 搜索反馈支部
            office_ids = Office.query.filter(Office.name.like(f'%{search_query}%')).with_entities(Office.id).all()
            office_ids = [id[0] for id in office_ids]
            if office_ids:
                problems = query.filter(Problem.office_id.in_(office_ids)).all()
            else:
                problems = []
        else:
            # 搜索特定字段
            field_problems = ProblemField.query.filter(
                ProblemField.field_name == search_field,
                ProblemField.field_value.like(f'%{search_query}%')
            ).with_entities(ProblemField.problem_id).all()
            problem_ids = [pid[0] for pid in field_problems]
            if problem_ids:
                problems = query.filter(Problem.id.in_(problem_ids)).all()
            else:
                problems = []
    else:
        problems = query.all()

    # 获取所有规则，用于显示表头，按order字段排序
    rules = Rule.query.order_by(Rule.order).all()

    # 检查用户是否有编辑和删除权限（科室用户也有编辑权限）
    has_edit_permission = current_user.role in ['admin', 'department', 'office', 'section']
    
    # 分页处理
    page = request.args.get('page', 1, type=int)
    per_page = 15
    total = len(problems)
    start_index = (page - 1) * per_page
    end_index = start_index + per_page
    paginated_problems = problems[start_index:end_index]
    
    # 计算分页信息
    total_pages = (total + per_page - 1) // per_page
    pagination = {
        'current_page': page,
        'total_pages': total_pages,
        'has_prev': page > 1,
        'has_next': page< total_pages,
        'prev_page': page - 1,
        'next_page': page + 1,
        'total_items': total
    }

    return render_template('main/view_problems.html', 
                         problems=paginated_problems, 
                         rules=rules, 
                         has_edit_permission=has_edit_permission,
                         search_query=search_query,
                         search_field=search_field,
                         pagination=pagination)


@bp.route('/problem/edit/<int:problem_id>', methods=['GET', 'POST'])
@login_required
def edit_problem(problem_id):
    # 检查权限
    if current_user.role not in ['admin', 'department', 'office']:
        flash('没有编辑权限')
        return redirect(url_for('main.view_problems'))
    
    problem = Problem.query.get_or_404(problem_id)
    
    # 检查权限范围
    if current_user.role == 'department':
        department_offices = Office.query.filter_by(department_id=current_user.department_id).all()
        office_ids = [office.id for office in department_offices]
        if problem.office_id not in office_ids:
            flash('没有权限编辑此问题')
            return redirect(url_for('main.view_problems'))
    elif current_user.role == 'office':
        if problem.office_id != current_user.office_id:
            flash('没有权限编辑此问题')
            return redirect(url_for('main.view_problems'))
    
    if request.method == 'POST':
        # 更新问题记录
        problem.office_id = request.form['office_id']
        
        # 更新动态字段
        rules = Rule.query.order_by(Rule.order).all()
        for rule in rules:
            field_value = request.form.get(rule.field_name)
            if field_value is not None:
                # 查找或创建字段记录
                field = ProblemField.query.filter_by(problem_id=problem.id, field_name=rule.field_name).first()
                if field:
                    field.field_value = field_value
                else:
                    field = ProblemField(
                        problem_id=problem.id,
                        field_name=rule.field_name,
                        field_value=field_value
                    )
                    db.session.add(field)
        
        db.session.commit()
        flash('问题编辑成功')
        return redirect(url_for('main.view_problems'))
    
    # 根据用户角色获取可选择的支部
    if current_user.role == 'admin':
        offices = Office.query.all()
    elif current_user.role == 'department':
        offices = Office.query.filter_by(department_id=current_user.department_id).all()
    elif current_user.role == 'office':
        offices = [Office.query.get(current_user.office_id)]
    else:
        # 科室用户只能选择自己所在的支部
        user_section = Section.query.get(current_user.section_id)
        offices = [user_section.office] if user_section else []
    
    rules = Rule.query.order_by(Rule.order).all()
    # 构建字段字典，便于在模板中显示
    field_dict = {field.field_name: field.field_value for field in problem.fields}
    
    return render_template('main/edit_problem.html', problem=problem, offices=offices, rules=rules, field_dict=field_dict)


@bp.route('/problem/delete/<int:problem_id>')
@login_required
def delete_problem(problem_id):
    # 检查权限
    if current_user.role not in ['admin', 'department', 'office']:
        flash('没有删除权限')
        return redirect(url_for('main.view_problems'))
    
    problem = Problem.query.get_or_404(problem_id)
    
    # 检查权限范围
    if current_user.role == 'department':
        department_offices = Office.query.filter_by(department_id=current_user.department_id).all()
        office_ids = [office.id for office in department_offices]
        sections = Section.query.filter(Section.office_id.in_(office_ids)).all()
        section_ids = [section.id for section in sections]
        if problem.section_id not in section_ids:
            flash('没有权限删除此问题')
            return redirect(url_for('main.view_problems'))
    elif current_user.role == 'office':
        sections = Section.query.filter_by(office_id=current_user.office_id).all()
        section_ids = [section.id for section in sections]
        if problem.section_id not in section_ids:
            flash('没有权限删除此问题')
            return redirect(url_for('main.view_problems'))
    
    # 删除相关的字段记录
    ProblemField.query.filter_by(problem_id=problem.id).delete()
    # 删除问题记录
    db.session.delete(problem)
    db.session.commit()
    
    flash('问题删除成功')
    return redirect(url_for('main.view_problems'))



@bp.route('/import', methods=['GET', 'POST'])
@login_required
def import_excel():
    if request.method == 'GET':
        return render_template('main/import_excel.html')
    else:
        # 处理文件上传
        if 'file' not in request.files:
            return render_template('main/import_excel.html', error='请选择Excel文件')
        
        file = request.files['file']
        if file.filename == '':
            return render_template('main/import_excel.html', error='请选择Excel文件')
        
        if not file.filename.endswith('.xlsx'):
            return render_template('main/import_excel.html', error='请上传.xlsx格式的Excel文件')
        
        try:
            # 读取Excel文件
            df = pd.read_excel(file)
            
            # 检查必要的列
            required_columns = ['反馈支部', '反馈科室', '反馈人', '问题类型', '问题来源', '收集日期', '问题描述', '解决方案', '责任人', '解决进展']
            for col in required_columns:
                if col not in df.columns:
                    return render_template('main/import_excel.html', error=f'Excel文件缺少必要的列：{col}')
            
            # 导入数据
            imported_count = 0
            
            for index, row in df.iterrows():
                # 查找反馈支部
                office = Office.query.filter_by(name=row['反馈支部']).first()
                if not office:
                    continue
                
                # 查找反馈科室
                section = Section.query.filter_by(name=row['反馈科室'], office_id=office.id).first()
                if not section:
                    continue
                
                # 创建问题记录
                problem = Problem(
                    office_id=office.id,
                    section_id=section.id
                )
                db.session.add(problem)
                db.session.flush()
                
                # 添加字段
                fields = [
                    ('反馈科室', row['反馈科室']),
                    ('反馈人', row['反馈人']),
                    ('问题类型', row['问题类型']),
                    ('问题来源', row['问题来源']),
                    ('收集日期', str(row['收集日期']) if pd.notna(row['收集日期']) else ''),
                    ('问题描述', row['问题描述']),
                    ('解决方案', row['解决方案']),
                    ('责任人', row['责任人']),
                    ('解决进展', row['解决进展'])
                ]
                
                for field_name, field_value in fields:
                    if pd.notna(field_value):
                        problem_field = ProblemField(
                            problem_id=problem.id,
                            field_name=field_name,
                            field_value=str(field_value)
                        )
                        db.session.add(problem_field)
                
                imported_count += 1
            
            db.session.commit()
            return render_template('main/import_excel.html', message=f'成功导入 {imported_count} 条数据')
            
        except Exception as e:
            db.session.rollback()
            return render_template('main/import_excel.html', error=f'导入失败：{str(e)}')

@bp.route('/export')
@login_required
def export_excel():
    if current_user.role == 'admin':
        problems = Problem.query.all()
    elif current_user.role == 'department':
        department_offices = Office.query.filter_by(department_id=current_user.department_id).all()
        office_ids = [office.id for office in department_offices]
        problems = Problem.query.filter(Problem.office_id.in_(office_ids)).all()
    elif current_user.role == 'office':
        problems = Problem.query.filter_by(office_id=current_user.office_id).all()
    else:
        # 科室用户只能查看自己所属支部的问题
        user_section = Section.query.get(current_user.section_id)
        if user_section:
            problems = Problem.query.filter_by(office_id=user_section.office_id).all()
        else:
            problems = []
    
    # 获取所有规则，用于生成表头，按order字段排序
    rules = Rule.query.order_by(Rule.order).all()
    
    data = []
    for problem in problems:
        row = {
            '序号': problem.id,
            '反馈支部': problem.office.name if problem.office else '无',
            '所属部门': problem.office.department.name if problem.office and problem.office.department else '无'
        }
        # 构建字段字典，便于查找
        field_dict = {field.field_name: field.field_value for field in problem.fields}
        # 添加动态字段
        for rule in rules:
            row[rule.field_name] = field_dict.get(rule.field_name, '')
        data.append(row)
    
    df = pd.DataFrame(data)
    output = io.BytesIO()
    
    with pd.ExcelWriter(output, engine='openpyxl') as writer:
        df.to_excel(writer, index=False, sheet_name='问题清单')
        
        # 获取工作表对象
        worksheet = writer.sheets['问题清单']
        
        # 调整列宽
        for column in worksheet.columns:
            max_length = 0
            column_letter = column[0].column_letter
            for cell in column:
                try:
                    if cell.value:
                        max_length = max(max_length, len(str(cell.value)))
                except:
                    pass
            adjusted_width = min(max_length + 2, 50)  # 最大宽度限制为50
            worksheet.column_dimensions[column_letter].width = adjusted_width
    
    output.seek(0)
    return send_file(output, download_name='问题清单.xlsx', as_attachment=True)