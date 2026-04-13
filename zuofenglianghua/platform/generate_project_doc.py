from docx import Document
from docx.shared import Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH

# 创建文档
doc = Document()

# 添加标题
doc.add_heading('技术保障部党总支部党建工作平台项目说明书', level=1)

# 添加版本信息
version_paragraph = doc.add_paragraph()
version_paragraph.add_run('版本：v1.0.0\n')
version_paragraph.add_run('日期：2026年4月1日\n')
version_paragraph.add_run('维护团队：技术保障部信息管理组')

# 添加目录
doc.add_heading('目录', level=2)
doc.add_paragraph('1. 项目概述')
doc.add_paragraph('2. 技术架构')
doc.add_paragraph('3. 系统架构')
doc.add_paragraph('4. 数据模型')
doc.add_paragraph('5. 功能模块')
doc.add_paragraph('6. 用户界面设计')
doc.add_paragraph('7. 部署与运行')
doc.add_paragraph('8. 系统特点')
doc.add_paragraph('9. 未来规划')

# 1. 项目概述
doc.add_heading('1. 项目概述', level=2)
doc.add_paragraph('项目名称：技术保障部党总支部党建工作平台')
doc.add_paragraph('项目定位：该平台是一个基于Web的党建工作管理系统，主要用于收集、管理和统计技术保障部各科室的办实事问题，实现问题的规范化管理和数据分析。')

doc.add_heading('核心价值', level=3)
core_values = [
    '实现问题收集的规范化和流程化管理',
    '提供多维度的数据统计和分析功能',
    '支持不同权限级别用户的操作管理',
    '实现Excel数据的导入导出功能'
]
for value in core_values:
    doc.add_paragraph(f'• {value}')

# 2. 技术架构
doc.add_heading('2. 技术架构', level=2)
doc.add_heading('2.1 技术栈', level=3)
tech_stack = [
    '后端框架：Flask 2.x',
    'ORM框架：SQLAlchemy',
    '数据库：SQLite',
    '前端模板：Jinja2',
    '数据处理：Pandas',
    '权限管理：Flask-Login'
]
for tech in tech_stack:
    doc.add_paragraph(f'• {tech}')

doc.add_heading('2.2 系统架构', level=3)
doc.add_paragraph('采用分层架构设计：')
architecture_layers = [
    '表示层：Jinja2模板渲染',
    '控制层：Flask蓝图和视图函数',
    '业务逻辑层：模型和服务层',
    '数据层：SQLAlchemy ORM'
]
for layer in architecture_layers:
    doc.add_paragraph(f'• {layer}')

# 3. 系统架构
doc.add_heading('3. 系统架构', level=2)
doc.add_heading('3.1 目录结构', level=3)
directory_structure = '''技术保障部党总支部党建工作平台/
├── app/                          # 应用主目录
│   ├── models/                   # 平台核心模型
│   │   └── models.py             # 用户、部门、支部、科室模型
│   ├── subsystems/               # 子系统目录
│   │   └── problem_collection/   # 办实事问题收集系统
│   │       ├── models/           # 问题收集模型
│   │       ├── templates/        # 问题收集模板
│   │       └── views/            # 问题收集视图
│   ├── templates/                # 平台通用模板
│   ├── views/                    # 平台通用视图
│   ├── __init__.py               # 应用初始化
│   └── config.py                 # 应用配置
├── instance/                     # 数据库文件目录
├── requirements.txt              # 项目依赖
└── run.py                        # 应用入口'''
doc.add_paragraph(directory_structure)

doc.add_heading('3.2 模块划分', level=3)
doc.add_paragraph('3.2.1 平台核心模块')
core_modules = [
    '用户认证模块：处理用户登录、注册和权限验证',
    '用户管理模块：管理平台用户信息',
    '个人资料模块：用户个人信息管理和密码修改'
]
for module in core_modules:
    doc.add_paragraph(f'• {module}')

doc.add_paragraph('3.2.2 办实事问题收集系统模块')
problem_modules = [
    '问题管理模块：问题的添加、编辑、删除和查询',
    '统计分析模块：问题数据的统计和可视化',
    '数据导入导出模块：Excel数据的导入导出功能'
]
for module in problem_modules:
    doc.add_paragraph(f'• {module}')

# 4. 数据模型
doc.add_heading('4. 数据模型', level=2)

doc.add_heading('4.1 平台核心模型', level=3)
doc.add_paragraph('User（用户模型）')
user_model = '''class User(UserMixin, db.Model):
    id = db.Column(Integer, primary_key=True)
    username = db.Column(String(100), unique=True, nullable=False)
    password_hash = db.Column(String(200), nullable=False)
    department_id = db.Column(Integer, db.ForeignKey('department.id'))
    office_id = db.Column(Integer, db.ForeignKey('office.id'))
    section_id = db.Column(Integer, db.ForeignKey('section.id'))
    role = db.Column(String(20), nullable=False)  # admin, department, office, section'''
doc.add_paragraph(user_model)

doc.add_paragraph('Department（部门模型）')
department_model = '''class Department(db.Model):
    id = db.Column(Integer, primary_key=True)
    name = db.Column(String(100), unique=True, nullable=False)
    users = db.relationship('User', backref='department', lazy='dynamic')
    offices = db.relationship('Office', backref='department', lazy='dynamic')'''
doc.add_paragraph(department_model)

doc.add_paragraph('Office（支部模型）')
office_model = '''class Office(db.Model):
    id = db.Column(Integer, primary_key=True)
    name = db.Column(String(100), nullable=False)
    department_id = db.Column(Integer, db.ForeignKey('department.id'), nullable=False)
    users = db.relationship('User', backref='office', lazy='dynamic')
    sections = db.relationship('Section', backref='office', lazy='dynamic')'''
doc.add_paragraph(office_model)

doc.add_paragraph('Section（科室模型）')
section_model = '''class Section(db.Model):
    id = db.Column(Integer, primary_key=True)
    name = db.Column(String(100), nullable=False)
    office_id = db.Column(Integer, db.ForeignKey('office.id'), nullable=False)
    users = db.relationship('User', backref='section', lazy='dynamic')'''
doc.add_paragraph(section_model)

doc.add_heading('4.2 办实事问题收集系统模型', level=3)
doc.add_paragraph('Problem（问题模型）')
problem_model = '''class Problem(db.Model):
    id = db.Column(Integer, primary_key=True)
    office_id = db.Column(Integer, db.ForeignKey('office.id'), nullable=False)
    section_id = db.Column(Integer, db.ForeignKey('section.id'), nullable=True)
    created_at = db.Column(DateTime, default=datetime.utcnow)
    updated_at = db.Column(DateTime, default=datetime.utcnow, onupdate=datetime.utcnow)'''
doc.add_paragraph(problem_model)

doc.add_paragraph('ProblemField（问题字段模型）')
problem_field_model = '''class ProblemField(db.Model):
    id = db.Column(Integer, primary_key=True)
    problem_id = db.Column(Integer, db.ForeignKey('problem.id'), nullable=False)
    field_name = db.Column(String(100), nullable=False)
    field_value = db.Column(Text)'''
doc.add_paragraph(problem_field_model)

doc.add_paragraph('Rule（录入规则模型）')
rule_model = '''class Rule(db.Model):
    id = db.Column(Integer, primary_key=True)
    field_name = db.Column(String(100), nullable=False)
    field_type = db.Column(String(50), default='text')  # text, select, date, textarea
    allowed_values = db.Column(Text)
    is_required = db.Column(Boolean, default=True)
    validation_pattern = db.Column(String(255))
    order = db.Column(Integer, default=0)
    is_display_in_list = db.Column(Boolean, default=True)'''
doc.add_paragraph(rule_model)

doc.add_paragraph('StatRule（统计规则模型）')
stat_rule_model = '''class StatRule(db.Model):
    id = db.Column(Integer, primary_key=True)
    name = db.Column(String(100), nullable=False)
    field_name = db.Column(String(100), nullable=False)
    chart_type = db.Column(String(50), default='bar')  # bar, pie
    is_active = db.Column(Boolean, default=True)
    order = db.Column(Integer, default=0)
    user_type = db.Column(String(50), default='all')  # all, department, office'''
doc.add_paragraph(stat_rule_model)

# 5. 功能模块
doc.add_heading('5. 功能模块', level=2)

doc.add_heading('5.1 用户权限管理', level=3)
doc.add_paragraph('用户角色体系')
roles = [
    'admin：系统管理员，拥有所有权限',
    'department：部门级用户，可管理部门下所有支部和科室的问题',
    'office：支部级用户，可管理支部下所有科室的问题',
    'section：科室级用户，只能管理本科室的问题'
]
for role in roles:
    doc.add_paragraph(f'• {role}')

doc.add_paragraph('权限控制策略')
policies = [
    '基于角色的访问控制（RBAC）',
    '数据访问权限基于用户所属的部门、支部和科室',
    '操作权限根据用户角色动态调整'
]
for policy in policies:
    doc.add_paragraph(f'• {policy}')

doc.add_heading('5.2 问题管理功能', level=3)
doc.add_paragraph('问题添加')
add_features = [
    '支持自定义字段配置',
    '必填字段验证',
    '根据用户角色自动关联部门、支部和科室信息'
]
for feature in add_features:
    doc.add_paragraph(f'• {feature}')

doc.add_paragraph('问题编辑')
edit_features = [
    '支持问题字段的修改',
    '权限验证确保只能编辑有权限的问题'
]
for feature in edit_features:
    doc.add_paragraph(f'• {feature}')

doc.add_paragraph('问题查询')
query_features = [
    '关键字搜索',
    '多条件筛选（问题类型、问题来源、解决进展等）',
    '分页显示（每页25条）'
]
for feature in query_features:
    doc.add_paragraph(f'• {feature}')

doc.add_paragraph('批量操作')
batch_features = [
    '支持批量删除功能',
    '多选框选择和全选功能',
    '确认提示防止误操作'
]
for feature in batch_features:
    doc.add_paragraph(f'• {feature}')

doc.add_heading('5.3 数据统计分析', level=3)
doc.add_paragraph('统计指标')
metrics = [
    '总问题数',
    '已解决问题数',
    '处理中问题数',
    '解决率统计'
]
for metric in metrics:
    doc.add_paragraph(f'• {metric}')

doc.add_paragraph('部门/支部/科室对比')
comparison = [
    '各科室问题数量对比',
    '各科室解决率对比',
    '按角色权限显示相应范围的数据'
]
for item in comparison:
    doc.add_paragraph(f'• {item}')

doc.add_paragraph('可视化图表')
charts = [
    '柱状图：显示不同类型问题的数量分布',
    '饼图：显示不同状态问题的占比',
    '自定义统计规则配置'
]
for chart in charts:
    doc.add_paragraph(f'• {chart}')

doc.add_heading('5.4 数据导入导出', level=3)
doc.add_paragraph('Excel导入')
import_features = [
    '支持.xlsx格式文件导入',
    '字段自动映射和验证',
    '日期格式自动转换（支持yyyy/mm/dd、yyyy-mm-dd等格式）',
    '导入结果反馈'
]
for feature in import_features:
    doc.add_paragraph(f'• {feature}')

doc.add_paragraph('Excel导出')
export_features = [
    '按照指定格式导出问题数据',
    '包含完整的问题信息和字段',
    '自动调整列宽优化显示效果'
]
for feature in export_features:
    doc.add_paragraph(f'• {feature}')

# 6. 用户界面设计
doc.add_heading('6. 用户界面设计', level=2)

doc.add_heading('6.1 主要页面', level=3)
pages = [
    '登录页面：用户认证入口，用户名密码验证',
    '仪表盘页面：统计数据概览，问题解决率展示，各科室对比数据',
    '问题清单页面：问题列表展示，筛选和搜索功能，批量操作按钮，分页导航',
    '问题编辑页面：表单字段编辑，字段验证和提示',
    'Excel导入页面：文件上传界面，导入状态反馈'
]
for page in pages:
    doc.add_paragraph(f'• {page}')

doc.add_heading('6.2 界面特点', level=3)
doc.add_paragraph('响应式设计')
responsive = [
    '适配不同屏幕尺寸',
    '移动端友好'
]
for item in responsive:
    doc.add_paragraph(f'• {item}')

doc.add_paragraph('交互优化')
interaction = [
    '鼠标悬停显示详细信息',
    '状态颜色区分（已解决、处理中、待解决）',
    '操作按钮直观易用'
]
for item in interaction:
    doc.add_paragraph(f'• {item}')

# 7. 部署与运行
doc.add_heading('7. 部署与运行', level=2)

doc.add_heading('7.1 环境要求', level=3)
requirements = [
    'Python 3.8+',
    'Flask 2.x',
    'SQLAlchemy',
    'Pandas',
    'Openpyxl（Excel处理）'
]
for req in requirements:
    doc.add_paragraph(f'• {req}')

doc.add_heading('7.2 安装步骤', level=3)
steps = [
    '安装依赖：pip install -r requirements.txt',
    '初始化数据库：系统首次运行自动创建',
    '启动服务：python run.py'
]
for i, step in enumerate(steps, 1):
    doc.add_paragraph(f'{i}. {step}')

doc.add_heading('7.3 运行配置', level=3)
config = [
    '默认地址：http://127.0.0.1:5000',
    '默认管理员账户：admin/admin123',
    '数据库文件：instance/platform.db'
]
for item in config:
    doc.add_paragraph(f'• {item}')

# 8. 系统特点
doc.add_heading('8. 系统特点', level=2)

doc.add_paragraph('8.1 灵活性')
flexibility = [
    '自定义字段规则配置',
    '统计规则可定制',
    '支持多角色权限管理'
]
for item in flexibility:
    doc.add_paragraph(f'• {item}')

doc.add_paragraph('8.2 可扩展性')
scalability = [
    '子系统模块化设计',
    '易于添加新的功能模块',
    '数据库模型设计支持扩展'
]
for item in scalability:
    doc.add_paragraph(f'• {item}')

doc.add_paragraph('8.3 易用性')
usability = [
    '直观的用户界面',
    '清晰的权限提示',
    '完善的错误处理和提示信息'
]
for item in usability:
    doc.add_paragraph(f'• {item}')

doc.add_paragraph('8.4 安全性')
security = [
    '密码哈希存储',
    '基于角色的访问控制',
    '输入验证和防注入处理'
]
for item in security:
    doc.add_paragraph(f'• {item}')

# 9. 未来规划
doc.add_heading('9. 未来规划', level=2)
plans = [
    '添加问题跟踪和提醒功能',
    '实现更多数据可视化图表',
    '支持更多数据导入导出格式',
    '添加移动端适配优化',
    '实现数据备份和恢复功能'
]
for plan in plans:
    doc.add_paragraph(f'• {plan}')

# 保存文档
doc.save('技术保障部党总支部党建工作平台项目说明书.docx')
print('项目说明书已生成：技术保障部党总支部党建工作平台项目说明书.docx')
