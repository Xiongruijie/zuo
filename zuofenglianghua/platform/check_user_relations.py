from app import create_app, db
from app.models.models import User, Department, Office, Section

app = create_app()

with app.app_context():
    print("检查用户与部门/支部/科室的关联关系...")
    
    users = User.query.all()
    
    for user in users:
        print(f"\n用户: {user.username} (角色: {user.role})")
        
        if user.role == 'department':
            if user.department:
                print(f"  部门: {user.department.name}")
                print(f"  部门ID: {user.department.id}")
                print(f"  该部门下的支部:")
                for office in user.department.offices:
                    print(f"    - {office.name}")
                    print(f"      该支部下的科室:")
                    for section in office.sections:
                        print(f"        * {section.name} (ID: {section.id})")
            else:
                print(f"  ❌ 未关联部门")
                
        elif user.role == 'office':
            if user.office:
                print(f"  支部: {user.office.name}")
                print(f"  支部ID: {user.office.id}")
                print(f"  该支部下的科室:")
                for section in user.office.sections:
                    print(f"    - {section.name} (ID: {section.id})")
            else:
                print(f"  ❌ 未关联支部")
                
        elif user.role == 'section':
            if user.section:
                print(f"  科室: {user.section.name}")
                print(f"  科室ID: {user.section.id}")
                if user.section.office:
                    print(f"  所属支部: {user.section.office.name}")
                    print(f"  支部ID: {user.section.office.id}")
                else:
                    print(f"  ❌ 科室未关联支部")
            else:
                print(f"  ❌ 未关联科室")
                
        elif user.role == 'admin':
            print(f"  admin角色，无部门/支部/科室关联")
    
    print("\n检查所有科室与支部的关联...")
    sections = Section.query.all()
    for section in sections:
        print(f"科室: {section.name} (ID: {section.id})")
        if section.office:
            print(f"  所属支部: {section.office.name} (ID: {section.office.id})")
        else:
            print(f"  ❌ 未关联支部")
