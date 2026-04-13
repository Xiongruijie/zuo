from docx import Document
from docx.shared import Pt, Inches
from docx.enum.text import WD_ALIGN_PARAGRAPH

def create_usage_manual():
    doc = Document()
    
    # 添加标题
    title = doc.add_heading('办实事问题收集系统 - 使用说明书', 0)
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    
    # 添加概述
    doc.add_heading('1. 系统概述', level=1)
    doc.add_paragraph('办实事问题收集系统是一个基于Web的问题收集、管理和统计平台，旨在帮助组织高效收集、跟踪和解决各类问题。系统采用分层架构设计，支持多角色用户访问，提供丰富的数据统计和导出功能。')
    
    # 用户角色
    doc.add_heading('2. 用户角色', level=1)
    table = doc.add_table(rows=1, cols=2)
    table.style = 'Table Grid'
    hdr_cells = table.rows[0].cells
    hdr_cells[0].text = '角色'
    hdr_cells[1].text = '权限说明'
    
    roles = [
        ('管理员', '拥有所有权限，可管理用户、规则、统计规则，查看所有数据'),
        ('部门用户', '可查看和管理本部门下属支部和科室的问题数据'),
        ('支部用户', '可查看和管理本支部下属科室的问题数据'),
        ('科室用户', '可查看和管理本科室的问题数据')
    ]
    
    for role, desc in roles:
        row_cells = table.add_row().cells
        row_cells[0].text = role
        row_cells[1].text = desc
    
    # 系统功能
    doc.add_heading('3. 系统功能', level=1)
    
    # 问题管理
    doc.add_heading('3.1 问题管理', level=2)
    
    doc.add_heading('录入问题', level=3)
    doc.add_paragraph('1. 点击导航栏"录入问题"')
    doc.add_paragraph('2. 根据表单填写问题信息（带*号为必填项）')
    doc.add_paragraph('3. 填写完成后点击"提交"保存')
    
    doc.add_heading('查看问题', level=3)
    doc.add_paragraph('1. 点击导航栏"查看问题"')
    doc.add_paragraph('2. 支持两种搜索方式：')
    doc.add_paragraph('   - 关键字搜索：输入关键字，选择搜索字段（所有字段、反馈支部或其他自定义字段）')
    doc.add_paragraph('   - 条件筛选：选择下拉字段的值进行多条件筛选')
    doc.add_paragraph('3. 支持分页浏览（每页15条）')
    doc.add_paragraph('4. 支持编辑和删除操作（根据权限）')
    
    doc.add_heading('Excel导入', level=3)
    doc.add_paragraph('1. 点击导航栏"导入Excel"')
    doc.add_paragraph('2. 上传.xlsx格式的Excel文件')
    doc.add_paragraph('3. Excel文件必须包含以下列：反馈支部、反馈科室、反馈人、问题类型、问题来源、收集日期、问题描述、解决方案、责任人、解决进展')
    doc.add_paragraph('4. 系统自动验证数据并导入')
    
    doc.add_heading('Excel导出', level=3)
    doc.add_paragraph('1. 点击导航栏"导出Excel"')
    doc.add_paragraph('2. 系统自动生成Excel文件并下载')
    doc.add_paragraph('3. Excel列宽根据内容自动调整')
    
    # 数据统计
    doc.add_heading('3.2 数据统计', level=2)
    
    doc.add_heading('首页统计', level=3)
    doc.add_paragraph('1. 显示问题总数和问题解决率')
    doc.add_paragraph('2. 问题解决率栏显示各科室已解决/问题总数')
    doc.add_paragraph('3. 根据自定义统计规则显示各类统计图表和数据')
    
    doc.add_heading('统计规则管理（管理员）', level=3)
    doc.add_paragraph('1. 点击"管理员" -> "统计规则管理"')
    doc.add_paragraph('2. 创建、编辑、删除统计规则')
    doc.add_paragraph('3. 设置图表类型（柱状图、饼图）')
    doc.add_paragraph('4. 设置显示顺序和适用用户类型')
    
    # 系统管理
    doc.add_heading('3.3 系统管理（管理员）', level=2)
    
    doc.add_heading('用户管理', level=3)
    doc.add_paragraph('1. 编辑用户信息和密码')
    doc.add_paragraph('2. 删除用户（保留管理员账户）')
    
    doc.add_heading('规则管理', level=3)
    doc.add_paragraph('1. 创建和管理问题录入规则')
    doc.add_paragraph('2. 设置字段类型（文本、下拉选择、日期、文本域）')
    doc.add_paragraph('3. 设置是否必填、验证规则')
    doc.add_paragraph('4. 设置是否在问题清单中显示')
    doc.add_paragraph('5. 调整字段顺序')
    
    doc.add_heading('数据备份与恢复', level=3)
    doc.add_paragraph('1. 数据备份：点击"数据备份"生成备份文件')
    doc.add_paragraph('2. 数据恢复：上传备份文件恢复数据')
    
    # 使用流程
    doc.add_heading('4. 使用流程', level=1)
    
    doc.add_heading('普通用户流程', level=2)
    doc.add_paragraph('1. 登录系统')
    doc.add_paragraph('2. 录入问题或查看问题')
    doc.add_paragraph('3. 根据权限进行编辑或删除操作')
    doc.add_paragraph('4. 查看统计数据')
    
    doc.add_heading('管理员流程', level=2)
    doc.add_paragraph('1. 登录系统')
    doc.add_paragraph('2. 配置系统规则和统计规则')
    doc.add_paragraph('3. 管理用户和部门结构')
    doc.add_paragraph('4. 定期备份数据')
    
    # 注意事项
    doc.add_heading('5. 注意事项', level=1)
    doc.add_paragraph('1. Excel导入文件必须严格按照指定格式，否则导入会失败')
    doc.add_paragraph('2. 删除问题操作不可恢复，请谨慎操作')
    doc.add_paragraph('3. 数据备份建议定期进行，以防数据丢失')
    doc.add_paragraph('4. 不同角色用户只能查看和管理权限范围内的数据')
    
    # 保存文档
    doc.save('h:\\程序开发\\zuofenglianghua\\办实事问题收集系统\\使用说明书.docx')
    print('使用说明书已生成：h:\\程序开发\\zuofenglianghua\\办实事问题收集系统\\使用说明书.docx')

def create_project_spec():
    doc = Document()
    
    # 添加标题
    title = doc.add_heading('办实事问题收集系统 - 项目说明书', 0)
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    
    # 添加概述
    doc.add_heading('1. 项目概述', level=1)
    doc.add_paragraph('办实事问题收集系统是一个基于Flask框架开发的Web应用，采用SQLAlchemy ORM和SQLite数据库，实现了问题收集、管理、统计和导出的完整功能。系统支持多角色权限控制，提供灵活的规则配置和数据统计功能。')
    
    # 技术栈
    doc.add_heading('2. 技术栈', level=1)
    table = doc.add_table(rows=1, cols=3)
    table.style = 'Table Grid'
    hdr_cells = table.rows[0].cells
    hdr_cells[0].text = '技术'
    hdr_cells[1].text = '版本'
    hdr_cells[2].text = '用途'
    
    tech_stack = [
        ('Python', '3.x', '开发语言'),
        ('Flask', '2.3.3', 'Web框架'),
        ('Flask-Login', '0.6.3', '用户认证'),
        ('Flask-SQLAlchemy', '3.0.5', 'ORM数据库操作'),
        ('Werkzeug', '2.3.7', 'WSGI工具库'),
        ('pandas', '2.1.4', '数据处理'),
        ('openpyxl', '3.1.2', 'Excel文件操作'),
        ('Bootstrap', '5.3.0', '前端框架'),
        ('Chart.js', '-', '数据可视化')
    ]
    
    for tech, version, usage in tech_stack:
        row_cells = table.add_row().cells
        row_cells[0].text = tech
        row_cells[1].text = version
        row_cells[2].text = usage
    
    # 系统架构
    doc.add_heading('3. 系统架构', level=1)
    
    doc.add_heading('3.1 目录结构', level=2)
    doc.add_paragraph('```')
    doc.add_paragraph('backend/')
    doc.add_paragraph('├── app/')
    doc.add_paragraph('│   ├── models/          # 数据模型定义')
    doc.add_paragraph('│   │   └── models.py')
    doc.add_paragraph('│   ├── templates/       # HTML模板')
    doc.add_paragraph('│   │   ├── admin/       # 管理员页面')
    doc.add_paragraph('│   │   ├── auth/        # 认证页面')
    doc.add_paragraph('│   │   ├── main/        # 主要功能页面')
    doc.add_paragraph('│   │   ├── profile/     # 用户资料页面')
    doc.add_paragraph('│   │   └── base.html    # 基础模板')
    doc.add_paragraph('│   ├── views/           # 视图函数')
    doc.add_paragraph('│   │   ├── admin.py     # 管理员视图')
    doc.add_paragraph('│   │   ├── auth.py      # 认证视图')
    doc.add_paragraph('│   │   ├── main.py      # 主要功能视图')
    doc.add_paragraph('│   │   └── profile.py   # 用户资料视图')
    doc.add_paragraph('│   ├── __init__.py      # 应用初始化')
    doc.add_paragraph('│   └── config.py        # 配置文件')
    doc.add_paragraph('├── instance/            # 实例文件夹（数据库文件）')
    doc.add_paragraph('├── run.py               # 应用入口')
    doc.add_paragraph('├── requirements.txt     # 依赖列表')
    doc.add_paragraph('└── start.bat            # 启动脚本')
    doc.add_paragraph('```')
    
    doc.add_heading('3.2 数据模型', level=2)
    doc.add_paragraph('系统包含以下主要数据模型：')
    doc.add_paragraph('1. User - 用户信息，支持四种角色（admin、department、office、section）')
    doc.add_paragraph('2. Department - 部门信息')
    doc.add_paragraph('3. Office - 支部信息，隶属于部门')
    doc.add_paragraph('4. Section - 科室信息，隶属于支部')
    doc.add_paragraph('5. Problem - 问题记录，关联支部和科室')
    doc.add_paragraph('6. ProblemField - 问题字段数据，支持动态字段')
    doc.add_paragraph('7. Rule - 录入规则，定义问题字段属性')
    doc.add_paragraph('8. StatRule - 统计规则，定义统计图表')
    
    doc.add_heading('3.3 核心功能模块', level=2)
    
    doc.add_heading('认证模块', level=3)
    doc.add_paragraph('1. 用户登录/登出')
    doc.add_paragraph('2. 密码加密存储')
    doc.add_paragraph('3. 角色权限控制')
    
    doc.add_heading('问题管理模块', level=3)
    doc.add_paragraph('1. 问题的增删改查')
    doc.add_paragraph('2. Excel导入导出')
    doc.add_paragraph('3. 搜索和筛选功能')
    
    doc.add_heading('统计模块', level=3)
    doc.add_paragraph('1. 自定义统计规则')
    doc.add_paragraph('2. 数据可视化（柱状图、饼图）')
    doc.add_paragraph('3. 多维度数据统计')
    
    doc.add_heading('系统管理模块', level=3)
    doc.add_paragraph('1. 用户管理')
    doc.add_paragraph('2. 规则管理')
    doc.add_paragraph('3. 数据备份恢复')
    
    # 部署说明
    doc.add_heading('4. 部署说明', level=1)
    
    doc.add_heading('4.1 环境要求', level=2)
    doc.add_paragraph('1. Python 3.8+')
    doc.add_paragraph('2. pip包管理器')
    doc.add_paragraph('3. SQLite数据库')
    
    doc.add_heading('4.2 安装步骤', level=2)
    doc.add_paragraph('1. 克隆项目代码')
    doc.add_paragraph('2. 安装依赖：pip install -r requirements.txt')
    doc.add_paragraph('3. 运行应用：python run.py 或 start.bat')
    doc.add_paragraph('4. 访问 http://127.0.0.1:5000')
    
    doc.add_heading('4.3 Docker部署', level=2)
    doc.add_paragraph('使用项目提供的Dockerfile和docker-compose.yml文件进行容器化部署：')
    doc.add_paragraph('```bash')
    doc.add_paragraph('docker-compose up -d')
    doc.add_paragraph('```')
    
    # 关键技术特点
    doc.add_heading('5. 关键技术特点', level=1)
    
    doc.add_heading('5.1 动态规则配置', level=2)
    doc.add_paragraph('1. 支持自定义问题字段')
    doc.add_paragraph('2. 灵活的字段类型和验证规则')
    doc.add_paragraph('3. 可控制字段在问题清单中的显示')
    
    doc.add_heading('5.2 权限控制系统', level=2)
    doc.add_paragraph('1. 基于角色的访问控制（RBAC）')
    doc.add_paragraph('2. 数据访问权限根据用户角色自动过滤')
    doc.add_paragraph('3. 管理员拥有最高权限')
    
    doc.add_heading('5.3 数据统计功能', level=2)
    doc.add_paragraph('1. 支持自定义统计规则')
    doc.add_paragraph('2. 多种图表类型展示')
    doc.add_paragraph('3. 支持按部门、支部、科室等维度统计')
    
    doc.add_heading('5.4 Excel处理', level=2)
    doc.add_paragraph('1. 支持批量数据导入导出')
    doc.add_paragraph('2. 自动调整Excel列宽')
    doc.add_paragraph('3. 数据验证和错误处理')
    
    # 扩展建议
    doc.add_heading('6. 扩展建议', level=1)
    doc.add_paragraph('1. 添加邮件通知功能：问题状态变更时发送邮件通知相关人员')
    doc.add_paragraph('2. 添加移动端适配：优化移动端访问体验')
    doc.add_paragraph('3. 添加数据报表功能：生成更丰富的统计报表')
    doc.add_paragraph('4. 添加问题跟踪功能：记录问题处理流程和时间线')
    doc.add_paragraph('5. 添加权限细分：更细粒度的权限控制')
    
    # 维护建议
    doc.add_heading('7. 维护建议', level=1)
    doc.add_paragraph('1. 定期备份数据库')
    doc.add_paragraph('2. 监控系统运行状态')
    doc.add_paragraph('3. 定期清理过期数据')
    doc.add_paragraph('4. 根据使用情况调整系统配置')
    
    # 版本信息
    doc.add_paragraph()
    doc.add_paragraph('---')
    doc.add_paragraph('版本信息：1.0.0')
    doc.add_paragraph('开发日期：2026年3月')
    doc.add_paragraph('开发团队：技术开发部')
    
    # 保存文档
    doc.save('h:\\程序开发\\zuofenglianghua\\办实事问题收集系统\\项目说明书.docx')
    print('项目说明书已生成：h:\\程序开发\\zuofenglianghua\\办实事问题收集系统\\项目说明书.docx')

if __name__ == '__main__':
    create_usage_manual()
    create_project_spec()
