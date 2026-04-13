from flask import Blueprint, render_template, redirect, url_for, flash, request
from flask_login import login_required, current_user
from app.models.models import User
from app import db

bp = Blueprint('profile', __name__)

@bp.route('/profile')
@login_required
def profile():
    return render_template('profile/profile.html')

@bp.route('/profile/change_password', methods=['GET', 'POST'])
@login_required
def change_password():
    if request.method == 'POST':
        old_password = request.form['old_password']
        new_password = request.form['new_password']
        confirm_password = request.form['confirm_password']
        
        if not current_user.check_password(old_password):
            flash('原密码错误')
            return redirect(url_for('profile.change_password'))
        
        if new_password != confirm_password:
            flash('新密码和确认密码不一致')
            return redirect(url_for('profile.change_password'))
        
        current_user.set_password(new_password)
        db.session.commit()
        flash('密码修改成功')
        return redirect(url_for('profile.profile'))
    
    return render_template('profile/change_password.html')