from app import create_app, db
from app.subsystems.problem_collection.models.models import Problem, ProblemField, Rule
from app.models.models import User, Section, Office

app = create_app()

with app.app_context():
    print("测试统计数据准确性...")
    
    # 获取所有问题
    problems = Problem.query.all()
    print(f"问题总数: {len(problems)}")
    
    # 统计各科室问题
    print("\n各科室问题统计:")
    sections = Section.query.all()
    for section in sections:
        section_problems = Problem.query.filter_by(section_id=section.id).all()
        print(f"  {section.name}: {len(section_problems)}个问题")
    
    # 统计解决进展
    print("\n解决进展统计:")
    from sqlalchemy import func
    
    # 统计已解决问题数
    solved_count = db.session.query(func.count(ProblemField.id)).join(Problem).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
    print(f"  已解决: {solved_count}个")
    
    # 统计处理中问题数
    in_progress_count = db.session.query(func.count(ProblemField.id)).join(Problem).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '处理中').scalar() or 0
    print(f"  处理中: {in_progress_count}个")
    
    # 统计待解决问题数
    pending_count = db.session.query(func.count(ProblemField.id)).join(Problem).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '待解决').scalar() or 0
    print(f"  待解决: {pending_count}个")
    
    # 统计各科室解决率
    print("\n各科室问题解决率:")
    for section in sections:
        section_total = Problem.query.filter_by(section_id=section.id).count()
        if section_total > 0:
            section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.section_id == section.id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
            section_solve_rate = (section_solved / section_total * 100)
            print(f"  {section.name}: {section_solved}/{section_total} ({section_solve_rate:.1f}%)")
        else:
            print(f"  {section.name}: 0/0 (0.0%)")
    
    # 检查统计规则
    print("\n统计规则:")
    from app.subsystems.problem_collection.models.models import StatRule
    stat_rules = StatRule.query.filter_by(is_active=True).all()
    for rule in stat_rules:
        print(f"  {rule.name} - {rule.field_name}")
        
        # 获取统计数据
        stat_data = db.session.query(
            ProblemField.field_value.label('label'),
            func.count(ProblemField.id).label('count')
        ).join(Problem).filter(ProblemField.field_name == rule.field_name).group_by(ProblemField.field_value).all()
        
        for item in stat_data:
            print(f"    {item.label}: {item.count}")
    
    print("\n统计测试完成！")
