insert into countries (id, name) values
    (1, 'Sri Lanka'),
    (2, 'India'),
    (3, 'United Kingdom')
on duplicate key update name = values(name);

insert into cities (id, name, country_id) values
    (1, 'Colombo', 1),
    (2, 'Kandy', 1),
    (3, 'Galle', 1),
    (4, 'Chennai', 2),
    (5, 'Mumbai', 2),
    (6, 'London', 3)
on duplicate key update name = values(name), country_id = values(country_id);