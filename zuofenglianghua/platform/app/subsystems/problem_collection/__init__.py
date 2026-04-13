from flask import Blueprint
import os

# 获取当前文件所在目录
current_dir = os.path.dirname(os.path.abspath(__file__))
template_folder = os.path.join(current_dir, 'templates')

bp = Blueprint('problem_collection', __name__, template_folder=template_folder)

from app.subsystems.problem_collection import views
