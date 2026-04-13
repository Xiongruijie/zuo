from app import create_app, db
from app.models.models import User
from app.subsystems.problem_collection.models.models import Problem, ProblemField
from flask_login import login_user

app = create_app()

with app.app_context():
    print("测试不同角色用户的统计数据...")
    
    # 获取所有用户
    users = User.query.all()
    
    for user in users:
        print(f"\n{'='*50}")
        print(f"测试用户: {user.username} (角色: {user.role})")
        
        # 模拟登录
        with app.test_request_context():
            login_user(user)
            
            # 获取用户权限范围内的问题过滤条件
            def get_problem_filter():
                from sqlalchemy import and_, or_
                
                if user.role == 'admin':
                    return True
                elif user.role == 'department':
                    office_ids = [office.id for office in user.department.offices]
                    return Problem.office_id.in_(office_ids)
                elif user.role == 'office':
                    return Problem.office_id == user.office_id
                elif user.role == 'section':
                    return Problem.section_id == user.section_id
                return False
            
            # 获取统计数据
            problem_filter = get_problem_filter()
            total_problems = Problem.query.filter(problem_filter).count()
            
            # 计算解决率
            from sqlalchemy import func
            solved_count = db.session.query(func.count(ProblemField.id)).join(Problem).filter(problem_filter).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
            in_progress_count = db.session.query(func.count(ProblemField.id)).join(Problem).filter(problem_filter).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '处理中').scalar() or 0
            pending_count = db.session.query(func.count(ProblemField.id)).join(Problem).filter(problem_filter).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '待解决').scalar() or 0
            solve_rate = (solved_count / total_problems * 100) if total_problems > 0 else 0
            
            print(f"问题总数: {total_problems}")
            print(f"已解决: {solved_count}")
            print(f"处理中: {in_progress_count}")
            print(f"待解决: {pending_count}")
            print(f"解决率: {solve_rate:.1f}%")
            
            # 获取各科室解决情况
            print("\n各科室统计:")
            from app.models.models import Section
            
            if user.role == 'admin':
                sections = Section.query.all()
            elif user.role == 'department':
                sections = []
                for office in user.department.offices:
                    sections.extend(office.sections)
            elif user.role == 'office':
                sections = user.office.sections
            elif user.role == 'section':
                sections = [user.section]
            
            for section in sections:
                section_total = Problem.query.filter_by(section_id=section.id).count()
                section_solved = db.session.query(func.count(ProblemField.id)).join(Problem).filter(Problem.section_id == section.id).filter(ProblemField.field_name == '解决进展').filter(ProblemField.field_value == '已解决').scalar() or 0
                section_solve_rate = (section_solved / section_total * 100) if section_total > 0 else 0
                
                print(f"  {section.name} ({section.office.name}): {section_solved}/{section_total} ({section_solve_rate:.1f}%)")
    
    print(f"\n{'='*50}")
    print("测试完成！")
