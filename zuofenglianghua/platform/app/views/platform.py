from urllib.parse import urlparse

from flask import Blueprint, render_template, redirect, url_for, flash, current_app
from flask_login import login_required

bp = Blueprint('platform', __name__)

@bp.route('/')
@login_required
def index():
    return render_template('platform/dashboard.html')

@bp.route('/dashboard')
@login_required
def dashboard():
    return render_template('platform/dashboard.html')


@bp.route('/go/style-quant')
@login_required
def open_style_quant():
    target_url = (current_app.config.get('STYLE_QUANT_SYSTEM_URL') or '').strip()
    if not target_url:
        flash('未配置作风量化系统地址，请联系管理员。')
        return redirect(url_for('platform.dashboard'))

    parsed = urlparse(target_url)
    if not parsed.scheme:
        target_url = f'http://{target_url}'
        parsed = urlparse(target_url)

    if parsed.scheme not in {'http', 'https'}:
        flash('作风量化系统地址配置无效，请联系管理员。')
        return redirect(url_for('platform.dashboard'))

    return redirect(target_url)
