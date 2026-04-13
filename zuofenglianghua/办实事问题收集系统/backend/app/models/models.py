from datetime import datetime
from flask_login import UserMixin
from werkzeug.security import generate_password_hash, check_password_hash
from app import db, login_manager

class User(UserMixin, db.Model):
    id = db.Column(db.Integer, primary_key=True)
    username = db.Column(db.String(100), unique=True, nullable=False)
    password_hash = db.Column(db.String(200), nullable=False)
    department_id = db.Column(db.Integer, db.ForeignKey('department.id'), nullable=True)
    office_id = db.Column(db.Integer, db.ForeignKey('office.id'), nullable=True)
    section_id = db.Column(db.Integer, db.ForeignKey('section.id'), nullable=True)
    role = db.Column(db.String(20), nullable=False)  # admin, department, office, section
    
    def set_password(self, password):
        self.password_hash = generate_password_hash(password)
    
    def check_password(self, password):
        return check_password_hash(self.password_hash, password)

class Department(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    name = db.Column(db.String(100), unique=True, nullable=False)
    users = db.relationship('User', backref='department', lazy='dynamic')
    offices = db.relationship('Office', backref='department', lazy='dynamic')

class Office(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    name = db.Column(db.String(100), nullable=False)
    department_id = db.Column(db.Integer, db.ForeignKey('department.id'), nullable=False)
    users = db.relationship('User', backref='office', lazy='dynamic')
    sections = db.relationship('Section', backref='office', lazy='dynamic')

class Section(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    name = db.Column(db.String(100), nullable=False)
    office_id = db.Column(db.Integer, db.ForeignKey('office.id'), nullable=False)
    users = db.relationship('User', backref='section', lazy='dynamic')
    problems = db.relationship('Problem', backref='section', lazy='dynamic')

class Problem(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    office_id = db.Column(db.Integer, db.ForeignKey('office.id'), nullable=False)
    section_id = db.Column(db.Integer, db.ForeignKey('section.id'), nullable=True)
    created_at = db.Column(db.DateTime, default=datetime.utcnow)
    updated_at = db.Column(db.DateTime, default=datetime.utcnow, onupdate=datetime.utcnow)
    
    office = db.relationship('Office', backref=db.backref('problems', lazy='dynamic'))

class ProblemField(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    problem_id = db.Column(db.Integer, db.ForeignKey('problem.id'), nullable=False)
    field_name = db.Column(db.String(100), nullable=False)
    field_value = db.Column(db.Text)
    
    problem = db.relationship('Problem', backref=db.backref('fields', lazy='dynamic'))

class Rule(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    field_name = db.Column(db.String(100), nullable=False)
    field_type = db.Column(db.String(50), default='text')  # text, select, date, textarea
    allowed_values = db.Column(db.Text)
    is_required = db.Column(db.Boolean, default=True)
    validation_pattern = db.Column(db.String(255))
    order = db.Column(db.Integer, default=0)
    is_display_in_list = db.Column(db.Boolean, default=True)

class StatRule(db.Model):
    id = db.Column(db.Integer, primary_key=True)
    name = db.Column(db.String(100), nullable=False)
    field_name = db.Column(db.String(100), nullable=False)
    chart_type = db.Column(db.String(50), default='bar')  # bar, pie
    is_active = db.Column(db.Boolean, default=True)
    order = db.Column(db.Integer, default=0)
    user_type = db.Column(db.String(50), default='all')  # all, department, office

@login_manager.user_loader
def load_user(user_id):
    return User.query.get(int(user_id))