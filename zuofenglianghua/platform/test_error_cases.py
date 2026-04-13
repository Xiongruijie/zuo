from app import create_app, db
from app.models.models import User, Section

app = create_app()

with app.app_context():
    print("测试各种错误情况...")
    
    # 获取admin用户
    admin_user = User.query.filter_by(username='admin').first()
    
    if admin_user:
        print(f"\n测试admin用户的各种错误情况...")
        
        # 测试用例
        test_cases = [
            {
                'name': '空科室ID',
                'section_id': '',
                'expected_error': '请选择反馈科室'
            },
            {
                'name': '非数字科室ID',
                'section_id': 'abc',
                'expected_error': '科室选择无效'
            },
            {
                'name': '不存在的科室ID',
                'section_id': '999999',
                'expected_error': '科室不存在，请重新选择'
            },
            {
                'name': '有效科室ID',
                'section_id': '1',
                'expected_error': None
            }
        ]
        
        for test_case in test_cases:
            print(f"\n测试: {test_case['name']}")
            print(f"科室ID: {test_case['section_id']}")
            
            # 获取支部和科室
            office_id = None
            section_id = None
            
            if admin_user.role == 'admin':
                section_id = test_case['section_id']
                print(f"获取的section_id: {section_id}")
                
                if not section_id:
                    print(f"❌ {test_case['expected_error']}")
                else:
                    # 强制转换为整数
                    try:
                        section_id = int(section_id)
                        print(f"转换后的section_id: {section_id}")
                        
                        # 根据科室获取对应的支部
                        if section_id and not office_id:
                            section_obj = Section.query.get(section_id)
                            print(f"查询结果: {section_obj}")
                            if section_obj:
                                office_id = section_obj.office_id
                                print(f"获取到的office_id: {office_id}")
                            else:
                                print(f"❌ {test_case['expected_error']}")
                        
                        if not office_id:
                            print(f"❌ 无法确定反馈支部，请检查科室选择")
                        else:
                            print(f"✅ 成功获取支部ID: {office_id}")
                            
                    except ValueError:
                        print(f"❌ {test_case['expected_error']}")
    
    print("\n测试完成！")
