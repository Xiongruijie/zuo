from app import create_app, db
from app.subsystems.problem_collection.models.models import Rule, StatRule
from app.models.models import Department, Office, Section, User

app = create_app()

with app.app_context():
    print("测试系统管理功能...")
    
    # 测试添加部门
    print("\n1. 测试添加部门：")
    try:
        # 检查是否已存在测试部门
        test_dept = Department.query.filter_by(name='测试部门').first()
        if test_dept:
            db.session.delete(test_dept)
            db.session.commit()
            
        new_dept = Department(name='测试部门')
        db.session.add(new_dept)
        db.session.commit()
        print(f"✅ 成功添加部门：{new_dept.name} (ID: {new_dept.id})")
        
        # 清理测试数据
        db.session.delete(new_dept)
        db.session.commit()
        print("✅ 测试部门已清理")
        
    except Exception as e:
        db.session.rollback()
        print(f"❌ 添加部门失败：{str(e)}")
    
    # 测试添加支部
    print("\n2. 测试添加支部：")
    try:
        department = Department.query.first()
        if not department:
            print("❌ 没有部门数据，无法测试添加支部")
        else:
            # 检查是否已存在测试支部
            test_office = Office.query.filter_by(name='测试支部').first()
            if test_office:
                db.session.delete(test_office)
                db.session.commit()
                
            new_office = Office(name='测试支部', department_id=department.id)
            db.session.add(new_office)
            db.session.commit()
            print(f"✅ 成功添加支部：{new_office.name} (ID: {new_office.id})")
            
            # 清理测试数据
            db.session.delete(new_office)
            db.session.commit()
            print("✅ 测试支部已清理")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 添加支部失败：{str(e)}")
    
    # 测试添加科室
    print("\n3. 测试添加科室：")
    try:
        office = Office.query.first()
        if not office:
            print("❌ 没有支部数据，无法测试添加科室")
        else:
            # 检查是否已存在测试科室
            test_section = Section.query.filter_by(name='测试科室').first()
            if test_section:
                db.session.delete(test_section)
                db.session.commit()
                
            new_section = Section(name='测试科室', office_id=office.id)
            db.session.add(new_section)
            db.session.commit()
            print(f"✅ 成功添加科室：{new_section.name} (ID: {new_section.id})")
            
            # 清理测试数据
            db.session.delete(new_section)
            db.session.commit()
            print("✅ 测试科室已清理")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 添加科室失败：{str(e)}")
    
    # 测试添加规则
    print("\n4. 测试添加录入规则：")
    try:
        # 检查是否已存在测试规则
        test_rule = Rule.query.filter_by(field_name='测试字段').first()
        if test_rule:
            db.session.delete(test_rule)
            db.session.commit()
            
        new_rule = Rule(
            field_name='测试字段',
            field_type='text',
            is_required=True,
            is_display_in_list=True
        )
        db.session.add(new_rule)
        db.session.commit()
        print(f"✅ 成功添加录入规则：{new_rule.field_name} (ID: {new_rule.id})")
        
        # 清理测试数据
        db.session.delete(new_rule)
        db.session.commit()
        print("✅ 测试规则已清理")
        
    except Exception as e:
        db.session.rollback()
        print(f"❌ 添加录入规则失败：{str(e)}")
    
    # 测试添加统计规则
    print("\n5. 测试添加统计规则：")
    try:
        # 获取一个字段作为统计字段
        rule = Rule.query.first()
        if not rule:
            print("❌ 没有录入规则，无法测试添加统计规则")
        else:
            # 检查是否已存在测试统计规则
            test_stat_rule = StatRule.query.filter_by(name='测试统计').first()
            if test_stat_rule:
                db.session.delete(test_stat_rule)
                db.session.commit()
                
            new_stat_rule = StatRule(
                name='测试统计',
                field_name=rule.field_name,
                chart_type='bar',
                user_type='all'
            )
            db.session.add(new_stat_rule)
            db.session.commit()
            print(f"✅ 成功添加统计规则：{new_stat_rule.name} (ID: {new_stat_rule.id})")
            
            # 清理测试数据
            db.session.delete(new_stat_rule)
            db.session.commit()
            print("✅ 测试统计规则已清理")
            
    except Exception as e:
        db.session.rollback()
        print(f"❌ 添加统计规则失败：{str(e)}")
    
    print("\n测试完成！")
