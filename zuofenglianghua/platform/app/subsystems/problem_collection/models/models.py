from datetime import datetime
from app import db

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
