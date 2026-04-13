from flask import render_template, redirect, url_for, flash, request
from flask_login import login_required, current_user
from sqlalchemy import func
import pandas as pd
from io import BytesIO
from datetime import datetime
from app import db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule, StatRule
from app.subsystems.problem_collection import bp

@bp.route('/')
@login_required
def index():
    # 获取用户权限范围内的问题过滤条件
    def get_problem_filter():
        from sqlalchemy import and_, or_
        
        if current_user.role == 'admin':
            # admin可以查看所有问题
            return True
        elif current_user.role == 'department':
            # department可以查看其部门下所有支部和科室的问题
            office_ids = [office.id for office in current_user.department.offices]
            return Problem.office_id.in_(office_ids)
        elif current_user.role == 'office':
            # office可以查看其支部下所有科室的问题
            return Problem.office_id == current_user.office_id
        elif current_user.role == 'section':
            # section只能查看自己科室的问题
            return Problem.section_id == current_user.section_id
        return False
    
    # 获取统计数据
    problem_filter = get_problem_filter()
    total_problems = Problem.query.filter(problem_filter).count()
    
    # 计算解决率
    solved_count = db.session.query(func.count(ProblemField.id)).join(Problem).filter(problem_filter).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
    in_progress_count = db.session.query(func.count(ProblemField.id)).join(Problem).filter(problem_filter).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '处理中').scalar() or 0
    solve_rate = (solved_count / total_problems * 100) if total_problems > 0 else 0
    
    # 获取各科室解决情况
    section_comparison = []
    
    if current_user.role == 'admin':
        from app.models.models import Section
        sections = Section.query.all()
        for section in sections:
            section_total = Problem.query.filter_by(section_id=section.id).count()
            section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.section_id == section.id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
            section_solve_rate = (section_solved / section_total * 100) if section_total > 0 else 0
            
            section_comparison.append({
                'name': section.name,
                'office_name': section.office.name,
                'total': section_total,
                'solved': section_solved,
                'solve_rate': section_solve_rate
            })
    elif current_user.role == 'department':
        from app.models.models import Section
        # 获取部门下所有科室
        sections = []
        for office in current_user.department.offices:
            sections.extend(office.sections)
        for section in sections:
            section_total = Problem.query.filter_by(section_id=section.id).count()
            section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.section_id == section.id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
            section_solve_rate = (section_solved / section_total * 100) if section_total > 0 else 0
            
            section_comparison.append({
                'name': section.name,
                'office_name': section.office.name,
                'total': section_total,
                'solved': section_solved,
                'solve_rate': section_solve_rate
            })
    elif current_user.role == 'office':
        from app.models.models import Section
        # 获取支部下所有科室
        sections = current_user.office.sections
        for section in sections:
            section_total = Problem.query.filter_by(section_id=section.id).count()
            section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.section_id == section.id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
            section_solve_rate = (section_solved / section_total * 100) if section_total > 0 else 0
            
            section_comparison.append({
                'name': section.name,
                'office_name': section.office.name,
                'total': section_total,
                'solved': section_solved,
                'solve_rate': section_solve_rate
            })
    elif current_user.role == 'section':
        from app.models.models import Section
        # 只显示自己科室的信息
        section = current_user.section
        section_total = Problem.query.filter_by(section_id=section.id).count()
        section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.section_id == section.id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
        section_solve_rate = (section_solved / section_total * 100) if section_total > 0 else 0
        
        section_comparison.append({
            'name': section.name,
            'office_name': section.office.name,
            'total': section_total,
            'solved': section_solved,
            'solve_rate': section_solve_rate
        })
    
    # 获取统计规则
    stat_rules = StatRule.query.filter_by(is_active=True).order_by(StatRule.order).all()
    stats = []
    
    for rule in stat_rules:
        if rule.user_type == 'all' or (rule.user_type == 'department' and current_user.role == 'department') or (rule.user_type == 'office' and current_user.role == 'office'):
            stat_data = db.session.query(
                ProblemField.field_value.label('label'),
                func.count(ProblemField.id).label('count')
            ).join(Problem).filter(problem_filter).filter(ProblemField.field_name == rule.field_name).group_by(ProblemField.field_value).all()
            
            labels = [item.label for item in stat_data]
            data = [item.count for item in stat_data]
            
            stats.append({
                'name': rule.name,
                'chart_type': rule.chart_type,
                'labels': labels,
                'data': data
            })
    
    return render_template('main/statistics.html', 
                         total_problems=total_problems,
                         solved_count=solved_count,
                         in_progress_count=in_progress_count,
                         solve_rate=solve_rate,
                         section_comparison=section_comparison,
                         stats=stats)

@bp.route('/add_problem', methods=['GET', 'POST'])
@login_required
def add_problem():
    rules = Rule.query.order_by(Rule.order).all()
    
    # 为admin角色获取所有支部信息
    offices = []
    if current_user.role == 'admin':
        from app.models.models import Office
        offices = Office.query.all()
    
    if request.method == 'POST':
        # 获取支部和科室
        office_id = None
        section_id = None
        
        # 获取表单数据
        form_data = dict(request.form)
        print(f"表单数据: {form_data}")
        print(f"用户角色: {current_user.role}")
        
        if current_user.role == 'department':
            section_id = request.form.get('section')
            print(f"department角色，获取的section_id: {section_id}")
            if not section_id:
                flash('请选择反馈科室')
                return render_template('main/add_problem.html', rules=rules, offices=offices)
            # 强制转换为整数
            try:
                section_id = int(section_id)
                print(f"转换后的section_id: {section_id}")
            except ValueError:
                flash('科室选择无效')
                return render_template('main/add_problem.html', rules=rules, offices=offices)
        elif current_user.role == 'office':
            office_id = current_user.office_id
            section_id = request.form.get('section')
            print(f"office角色，获取的section_id: {section_id}, office_id: {office_id}")
            if not section_id:
                flash('请选择反馈科室')
                return render_template('main/add_problem.html', rules=rules, offices=offices)
            # 强制转换为整数
            try:
                section_id = int(section_id)
                print(f"转换后的section_id: {section_id}")
            except ValueError:
                flash('科室选择无效')
                return render_template('main/add_problem.html', rules=rules, offices=offices)
        elif current_user.role == 'section':
            office_id = current_user.section.office_id
            section_id = current_user.section_id
            print(f"section角色，获取的section_id: {section_id}, office_id: {office_id}")
        elif current_user.role == 'admin':
            section_id = request.form.get('section')
            print(f"admin角色，获取的section_id: {section_id}")
            if not section_id:
                flash('请选择反馈科室')
                return render_template('main/add_problem.html', rules=rules, offices=offices)
            # 强制转换为整数
            try:
                section_id = int(section_id)
                print(f"转换后的section_id: {section_id}")
            except ValueError:
                flash('科室选择无效')
                return render_template('main/add_problem.html', rules=rules, offices=offices)
        
        # 根据科室获取对应的支部
        if section_id and not office_id:
            from app.models.models import Section
            print(f"查询科室，ID: {section_id}")
            section = Section.query.get(section_id)
            print(f"查询结果: {section}")
            if section:
                office_id = section.office_id
                print(f"获取到的office_id: {office_id}")
                print(f"科室名称: {section.name}, 所属支部: {section.office.name}")
            else:
                print(f"科室ID {section_id} 不存在")
                flash('科室不存在，请重新选择')
                return render_template('main/add_problem.html', rules=rules, offices=offices)
        
        if not office_id:
            flash('无法确定反馈支部，请检查科室选择')
            return render_template('main/add_problem.html', rules=rules, offices=offices)
        
        # 创建问题记录
        problem = Problem(
            office_id=office_id,
            section_id=section_id
        )
        db.session.add(problem)
        db.session.flush()
        
        # 添加问题字段
        for rule in rules:
            field_value = request.form.get(rule.field_name)
            if field_value:
                problem_field = ProblemField(
                    problem_id=problem.id,
                    field_name=rule.field_name,
                    field_value=field_value
                )
                db.session.add(problem_field)
        
        db.session.commit()
        flash('问题录入成功')
        return redirect(url_for('problem_collection.view_problems'))
    
    return render_template('main/add_problem.html', rules=rules, offices=offices)

@bp.route('/view_problems')
@login_required
def view_problems():
    search_query = request.args.get('search', '')
    search_field = request.args.get('search_field', 'all')
    
    # 构建查询
    query = Problem.query
    
    # 根据用户角色过滤
    if current_user.role == 'department':
        from app.models.models import Office
        offices = Office.query.filter_by(department_id=current_user.department_id).all()
        office_ids = [office.id for office in offices]
        query = query.filter(Problem.office_id.in_(office_ids))
    elif current_user.role == 'office':
        query = query.filter_by(office_id=current_user.office_id)
    elif current_user.role == 'section':
        query = query.filter_by(section_id=current_user.section_id)
    
    # 科室筛选（仅admin和部门用户）
    sections = []
    if current_user.role == 'admin' or current_user.role == 'department':
        from app.models.models import Section
        if current_user.role == 'admin':
            sections = Section.query.all()
        else:
            # 部门用户只能看到本部门的科室
            sections = Section.query.join(Office).filter(Office.department_id == current_user.department_id).all()
        
        # 处理科室筛选
        section_ids = request.args.getlist('section')
        if section_ids:
            section_ids = [int(sid) for sid in section_ids if sid.isdigit()]
            if section_ids:
                query = query.filter(Problem.section_id.in_(section_ids))
    
    # 关键字搜索
    if search_query:
        if search_field == 'all':
            problem_ids = db.session.query(Problem.id).join(ProblemField).filter(ProblemField.field_value.contains(search_query)).all()
            problem_ids = [id[0] for id in problem_ids]
            if problem_ids:
                query = query.filter(Problem.id.in_(problem_ids))
            else:
                query = query.filter(Problem.id == -1)
        elif search_field == 'office':
            from app.models.models import Office
            offices = Office.query.filter(Office.name.contains(search_query)).all()
            office_ids = [office.id for office in offices]
            query = query.filter(Problem.office_id.in_(office_ids))
        else:
            problem_ids = db.session.query(Problem.id).join(ProblemField).filter(ProblemField.field_name == search_field).filter(ProblemField.field_value.contains(search_query)).all()
            problem_ids = [id[0] for id in problem_ids]
            if problem_ids:
                query = query.filter(Problem.id.in_(problem_ids))
            else:
                query = query.filter(Problem.id == -1)
    
    # 条件筛选（多选）
    rules = Rule.query.order_by(Rule.order).all()
    
    # 调试：打印规则信息
    print("规则信息:")
    for rule in rules:
        print(f"规则: {rule.field_name}, is_display_in_list: {rule.is_display_in_list}")
    from sqlalchemy import or_
    
    for rule in rules:
        if rule.field_type == 'select':
            filter_values = request.args.getlist(rule.field_name)
            if filter_values:
                # 对每个条件值创建一个过滤条件
                conditions = []
                for value in filter_values:
                    if value:
                        problem_ids = db.session.query(Problem.id).join(ProblemField).filter(ProblemField.field_name == rule.field_name).filter(ProblemField.field_value == value).all()
                        problem_ids = [id[0] for id in problem_ids]
                        if problem_ids:
                            conditions.append(Problem.id.in_(problem_ids))
                
                if conditions:
                    query = query.filter(or_(*conditions))
    
    # 年份筛选
    years = request.args.getlist('year')
    if years:
        year_conditions = []
        for year in years:
            if year:
                year_condition = Problem.created_at >= f'{year}-01-01'
                year_condition &= Problem.created_at<= f'{year}-12-31'
                year_conditions.append(year_condition)
        
        if year_conditions:
            query = query.filter(or_(*year_conditions))
    
    # 获取所有问题
    problems = query.all()
    
    # 预处理问题数据，创建字段字典
    problem_data = []
    for problem in problems:
        fields = ProblemField.query.filter_by(problem_id=problem.id).all()
        field_dict = {field.field_name: field.field_value for field in fields}
        problem_data.append({
            'id': problem.id,
            'office': problem.office,
            'fields': field_dict
        })
    
    # 获取所有年份
    from sqlalchemy import func
    all_years = db.session.query(func.extract('year', Problem.created_at).label('year')).distinct().order_by(func.extract('year', Problem.created_at).desc()).all()
    all_years = [int(year.year) for year in all_years]
    
    # 分页处理
    page = request.args.get('page', 1, type=int)
    per_page = 25
    total = len(problem_data)
    start_index = (page - 1) * per_page
    end_index = start_index + per_page
    paginated_problems = problem_data[start_index:end_index]
    
    # 计算分页信息
    total_pages = (total + per_page - 1) // per_page
    pagination = {
        'current_page': page,
        'total_pages': total_pages,
        'has_prev': page >1,
        'has_next': page< total_pages,
        'prev_page': page - 1,
        'next_page': page + 1,
        'total_items': total
    }
    
    has_edit_permission = current_user.role in ['admin', 'department', 'office', 'section']
    
    return render_template('main/view_problems.html', 
                         problems=paginated_problems, 
                         rules=rules, 
                         has_edit_permission=has_edit_permission,
                         search_query=search_query,
                         search_field=search_field,
                         pagination=pagination,
                         all_years=all_years,
                         sections=sections)

@bp.route('/problem/edit/<int:problem_id>', methods=['GET', 'POST'])
@login_required
def edit_problem(problem_id):
    problem = Problem.query.get_or_404(problem_id)
    
    # 检查权限
    if current_user.role == 'department':
        from app.models.models import Office
        office = Office.query.get(problem.office_id)
        if office.department_id != current_user.department_id:
            flash('无权限编辑此问题')
            return redirect(url_for('problem_collection.view_problems'))
    elif current_user.role == 'office' and problem.office_id != current_user.office_id:
        flash('无权限编辑此问题')
        return redirect(url_for('problem_collection.view_problems'))
    elif current_user.role == 'section' and problem.section_id != current_user.section_id:
        flash('无权限编辑此问题')
        return redirect(url_for('problem_collection.view_problems'))
    
    rules = Rule.query.order_by(Rule.order).all()
    
    if request.method == 'POST':
        # 更新问题字段
        for rule in rules:
            field_value = request.form.get(rule.field_name)
            problem_field = ProblemField.query.filter_by(problem_id=problem_id, field_name=rule.field_name).first()
            
            if field_value:
                if problem_field:
                    problem_field.field_value = field_value
                else:
                    problem_field = ProblemField(
                        problem_id=problem_id,
                        field_name=rule.field_name,
                        field_value=field_value
                    )
                    db.session.add(problem_field)
            elif problem_field:
                db.session.delete(problem_field)
        
        db.session.commit()
        flash('问题编辑成功')
        return redirect(url_for('problem_collection.view_problems'))
    
    # 准备表单数据
    form_data = {}
    for field in problem.fields:
        form_data[field.field_name] = field.field_value
    
    return render_template('main/edit_problem.html', problem=problem, rules=rules, form_data=form_data)

@bp.route('/problem/delete/<int:problem_id>')
@login_required
def delete_problem(problem_id):
    problem = Problem.query.get_or_404(problem_id)
    
    # 检查权限
    if current_user.role == 'department':
        from app.models.models import Office
        office = Office.query.get(problem.office_id)
        if office.department_id != current_user.department_id:
            flash('无权限删除此问题')
            return redirect(url_for('problem_collection.view_problems'))
    elif current_user.role == 'office' and problem.office_id != current_user.office_id:
        flash('无权限删除此问题')
        return redirect(url_for('problem_collection.view_problems'))
    elif current_user.role == 'section' and problem.section_id != current_user.section_id:
        flash('无权限删除此问题')
        return redirect(url_for('problem_collection.view_problems'))
    
    # 删除问题字段
    ProblemField.query.filter_by(problem_id=problem_id).delete()
    # 删除问题
    db.session.delete(problem)
    db.session.commit()
    
    flash('问题删除成功')
    return redirect(url_for('problem_collection.view_problems'))

@bp.route('/batch_delete_problems', methods=['POST'])
@login_required
def batch_delete_problems():
    problem_ids = request.form.getlist('problem_ids')
    
    if not problem_ids:
        flash('请选择要删除的问题')
        return redirect(url_for('problem_collection.view_problems'))
    
    deleted_count = 0
    
    for problem_id in problem_ids:
        try:
            problem = Problem.query.get(problem_id)
            
            if not problem:
                continue
            
            # 检查权限
            has_permission = True
            if current_user.role == 'department':
                from app.models.models import Office
                office = Office.query.get(problem.office_id)
                if office.department_id != current_user.department_id:
                    has_permission = False
            elif current_user.role == 'office' and problem.office_id != current_user.office_id:
                has_permission = False
            elif current_user.role == 'section' and problem.section_id != current_user.section_id:
                has_permission = False
            
            if has_permission:
                # 删除问题字段
                ProblemField.query.filter_by(problem_id=problem_id).delete()
                # 删除问题
                db.session.delete(problem)
                deleted_count += 1
        
        except Exception as e:
            continue
    
    if deleted_count > 0:
        db.session.commit()
        flash(f'成功删除 {deleted_count} 条问题')
    else:
        flash('没有权限删除选中的问题')
    
    return redirect(url_for('problem_collection.view_problems'))

@bp.route('/export_excel')
@login_required
def export_excel():
    from app.models.models import Section
    
    # 构建查询
    query = Problem.query
    
    # 根据用户角色过滤
    if current_user.role == 'department':
        from app.models.models import Office
        offices = Office.query.filter_by(department_id=current_user.department_id).all()
        office_ids = [office.id for office in offices]
        query = query.filter(Problem.office_id.in_(office_ids))
    elif current_user.role == 'office':
        query = query.filter_by(office_id=current_user.office_id)
    elif current_user.role == 'section':
        query = query.filter_by(section_id=current_user.section_id)
    
    problems = query.all()
    
    # 准备数据，按照指定的字段顺序
    data = []
    for problem in problems:
        # 获取所有字段值
        field_dict = {}
        fields = ProblemField.query.filter_by(problem_id=problem.id).all()
        for field in fields:
            field_dict[field.field_name] = field.field_value
        
        # 获取科室信息
        section_name = ''
        if problem.section_id:
            section = Section.query.get(problem.section_id)
            if section:
                section_name = section.name
        
        row = {
            '反馈支部': problem.office.name if problem.office else '无',
            '反馈科室': section_name,
            '反馈人': field_dict.get('反馈人', ''),
            '问题类型': field_dict.get('问题类型', ''),
            '问题来源': field_dict.get('问题来源', ''),
            '收集日期': field_dict.get('收集日期', ''),
            '问题描述': field_dict.get('问题描述', ''),
            '解决方案': field_dict.get('解决方案', ''),
            '责任人': field_dict.get('责任人', ''),
            '解决进展': field_dict.get('解决进展', '')
        }
        
        data.append(row)
    
    # 指定的字段顺序
    columns = ['反馈支部', '反馈科室', '反馈人', '问题类型', '问题来源', '收集日期', '问题描述', '解决方案', '责任人', '解决进展']
    df = pd.DataFrame(data, columns=columns)
    
    # 创建Excel文件
    output = BytesIO()
    with pd.ExcelWriter(output, engine='openpyxl') as writer:
        df.to_excel(writer, index=False, sheet_name='问题清单')
        
        # 调整列宽
        worksheet = writer.sheets['问题清单']
        for column in worksheet.columns:
            max_length = 0
            column_letter = column[0].column_letter
            for cell in column:
                try:
                    if len(str(cell.value)) > max_length:
                        max_length = len(str(cell.value))
                except:
                    pass
            adjusted_width = min(max_length + 2, 50)
            worksheet.column_dimensions[column_letter].width = adjusted_width
    
    output.seek(0)
    
    from flask import send_file
    filename = f'问题清单_{datetime.now().strftime("%Y%m%d_%H%M%S")}.xlsx'
    return send_file(output, mimetype='application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', as_attachment=True, download_name=filename)

@bp.route('/import', methods=['GET', 'POST'])
@login_required
def import_excel():
    if request.method == 'GET':
        return render_template('main/import_excel.html')
    else:
        if 'file' not in request.files:
            return render_template('main/import_excel.html', error='请选择Excel文件')
        
        file = request.files['file']
        if file.filename == '':
            return render_template('main/import_excel.html', error='请选择Excel文件')
        
        if not file.filename.endswith('.xlsx'):
            return render_template('main/import_excel.html', error='请上传.xlsx格式的Excel文件')
        
        try:
            df = pd.read_excel(file)
            
            required_columns = ['反馈支部', '反馈科室', '反馈人', '问题类型', '问题来源', '收集日期', '问题描述', '解决方案', '责任人', '解决进展']
            for col in required_columns:
                if col not in df.columns:
                    return render_template('main/import_excel.html', error=f'Excel文件缺少必要的列：{col}')
            
            imported_count = 0
            
            for index, row in df.iterrows():
                from app.models.models import Office, Section
                office = Office.query.filter_by(name=row['反馈支部']).first()
                if not office:
                    continue
                
                section = Section.query.filter_by(name=row['反馈科室'], office_id=office.id).first()
                if not section:
                    continue
                
                problem = Problem(
                    office_id=office.id,
                    section_id=section.id
                )
                db.session.add(problem)
                db.session.flush()
                
                # 处理收集日期，支持多种格式并转换为YYYY-MM-DD
                collection_date = ''
                if pd.notna(row['收集日期']):
                    date_value = row['收集日期']
                    try:
                        if isinstance(date_value, str):
                            # 处理字符串格式，如yyyy/mm/dd, yyyy-mm-dd等
                            # 尝试多种格式转换
                            import re
                            # 移除时间部分
                            date_str = re.split(r'[\sT]', date_value)[0]
                            # 替换/为-
                            date_str = date_str.replace('/', '-')
                            collection_date = date_str
                        else:
                            # 处理日期对象
                            collection_date = date_value.strftime('%Y-%m-%d')
                    except Exception as e:
                        # 如果转换失败，使用原始值
                        collection_date = str(date_value)
                
                fields = [
                    ('反馈科室', row['反馈科室']),
                    ('反馈人', row['反馈人']),
                    ('问题类型', row['问题类型']),
                    ('问题来源', row['问题来源']),
                    ('收集日期', collection_date),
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
