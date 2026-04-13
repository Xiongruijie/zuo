from flask import Blueprint, render_template, redirect, url_for, flash, request
from flask_login import login_required, current_user
from app import db
from app.models.models import User, Department, Office, Section

bp = Blueprint('user_management', __name__)

@bp.route('/admin/user-management')
@login_required
def user_management():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('platform.dashboard'))
    
    users = User.query.all()
    departments = Department.query.all()
    offices = Office.query.all()
    sections = Section.query.all()
    
    return render_template('admin/user_management.html', 
                         users=users,
                         departments=departments,
                         offices=offices,
                         sections=sections)

@bp.route('/admin/add-user', methods=['POST'])
@login_required
def add_user():
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('platform.dashboard'))
    
    username = request.form.get('username')
    password = request.form.get('password')
    role = request.form.get('role')
    department_id = request.form.get('department_id')
    office_id = request.form.get('office_id')
    section_id = request.form.get('section_id')
    
    if User.query.filter_by(username=username).first():
        flash('用户名已存在')
        return redirect(url_for('user_management.user_management'))
    
    user = User(username=username, role=role)
    user.set_password(password)
    
    if role == 'department':
        user.department_id = department_id
    elif role == 'office':
        user.office_id = office_id
    elif role == 'section':
        user.section_id = section_id
    
    db.session.add(user)
    db.session.commit()
    
    flash('用户添加成功')
    return redirect(url_for('user_management.user_management'))

@bp.route('/admin/edit-user/<int:user_id>', methods=['GET', 'POST'])
@login_required
def edit_user(user_id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('platform.dashboard'))
    
    user = User.query.get_or_404(user_id)
    
    if request.method == 'POST':
        password = request.form.get('password')
        role = request.form.get('role')
        department_id = request.form.get('department_id')
        office_id = request.form.get('office_id')
        section_id = request.form.get('section_id')
        
        if password:
            user.set_password(password)
        
        user.role = role
        
        if role == 'department':
            user.department_id = department_id
            user.office_id = None
            user.section_id = None
        elif role == 'office':
            user.department_id = None
            user.office_id = office_id
            user.section_id = None
        elif role == 'section':
            user.department_id = None
            user.office_id = None
            user.section_id = section_id
        else:
            user.department_id = None
            user.office_id = None
            user.section_id = None
        
        db.session.commit()
        flash('用户编辑成功')
        return redirect(url_for('user_management.user_management'))
    
    departments = Department.query.all()
    offices = Office.query.all()
    sections = Section.query.all()
    
    return render_template('admin/edit_user.html', 
                         user=user,
                         departments=departments,
                         offices=offices,
                         sections=sections)

@bp.route('/admin/delete-user/<int:user_id>')
@login_required
def delete_user(user_id):
    if current_user.role != 'admin':
        flash('无管理员权限')
        return redirect(url_for('platform.dashboard'))
    
    user = User.query.get_or_404(user_id)
    
    if user.role == 'admin':
        flash('不能删除管理员账户')
        return redirect(url_for('user_management.user_management'))
    
    db.session.delete(user)
    db.session.commit()
    
    flash('用户删除成功')
    return redirect(url_for('user_management.user_management'))
