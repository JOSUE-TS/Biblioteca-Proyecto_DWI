-- =====================================================================
--  Biblioteca - Carga de categorías y libros de ejemplo
--  Ejecutar en MySQL sobre la base `biblioteca` DESPUÉS de haber
--  iniciado Spring al menos una vez (para que Hibernate cree las tablas).
--
--  Se puede ejecutar varias veces: no duplica categorías ni libros
--  (compara por nombre de categoría y por título + autor).
-- =====================================================================

USE biblioteca;

-- ---------------------------------------------------------------------
-- 1. Categorías (nombre es UNIQUE, INSERT IGNORE evita duplicados)
-- ---------------------------------------------------------------------
INSERT IGNORE INTO categoria (nombre, descripcion) VALUES
  ('Literatura peruana',        'Novela, poesía y crónica de autores peruanos'),
  ('Literatura latinoamericana','Obras clave del boom y la narrativa de la región'),
  ('Clásicos universales',      'Grandes obras de la literatura mundial'),
  ('Programación',              'Lenguajes, algoritmos y buenas prácticas de código'),
  ('Bases de datos',            'Modelado, SQL y sistemas gestores de bases de datos'),
  ('Ingeniería de software',    'Diseño, arquitectura, patrones y procesos de desarrollo'),
  ('Matemáticas',               'Cálculo, álgebra y matemática discreta'),
  ('Historia',                  'Historia del Perú y del mundo');

-- ---------------------------------------------------------------------
-- 2. Libros (se cargan en una tabla temporal y luego se insertan
--    enlazados a su categoría por nombre)
-- ---------------------------------------------------------------------
DROP TEMPORARY TABLE IF EXISTS tmp_libros;
CREATE TEMPORARY TABLE tmp_libros (
  titulo     VARCHAR(255),
  autor      VARCHAR(255),
  editorial  VARCHAR(255),
  anio       INT,
  ejemplares INT,
  categoria  VARCHAR(255)
);

INSERT INTO tmp_libros (titulo, autor, editorial, anio, ejemplares, categoria) VALUES
  -- Literatura peruana
  ('Los ríos profundos',                 'José María Arguedas',        'Losada',            1958, 3, 'Literatura peruana'),
  ('La ciudad y los perros',             'Mario Vargas Llosa',         'Seix Barral',       1963, 4, 'Literatura peruana'),
  ('Conversación en La Catedral',        'Mario Vargas Llosa',         'Seix Barral',       1969, 2, 'Literatura peruana'),
  ('La casa verde',                      'Mario Vargas Llosa',         'Seix Barral',       1966, 2, 'Literatura peruana'),
  ('Los heraldos negros',                'César Vallejo',              'Peisa',             1918, 3, 'Literatura peruana'),
  ('Trilce',                             'César Vallejo',              'Peisa',             1922, 2, 'Literatura peruana'),
  ('El mundo es ancho y ajeno',          'Ciro Alegría',               'Ercilla',           1941, 2, 'Literatura peruana'),
  ('Tradiciones peruanas',               'Ricardo Palma',              'Peisa',             1872, 3, 'Literatura peruana'),
  ('Un mundo para Julius',               'Alfredo Bryce Echenique',    'Barral Editores',   1970, 2, 'Literatura peruana'),
  ('Comentarios reales de los incas',    'Inca Garcilaso de la Vega',  'Fondo de Cultura Económica', 1609, 2, 'Literatura peruana'),

  -- Literatura latinoamericana
  ('Cien años de soledad',               'Gabriel García Márquez',     'Sudamericana',      1967, 4, 'Literatura latinoamericana'),
  ('Pedro Páramo',                       'Juan Rulfo',                 'Fondo de Cultura Económica', 1955, 3, 'Literatura latinoamericana'),
  ('Ficciones',                          'Jorge Luis Borges',          'Sur',               1944, 2, 'Literatura latinoamericana'),
  ('Rayuela',                            'Julio Cortázar',             'Sudamericana',      1963, 2, 'Literatura latinoamericana'),
  ('La casa de los espíritus',           'Isabel Allende',             'Plaza & Janés',     1982, 2, 'Literatura latinoamericana'),

  -- Clásicos universales
  ('Don Quijote de la Mancha',           'Miguel de Cervantes',        'Alfaguara',         1605, 3, 'Clásicos universales'),
  ('Crimen y castigo',                   'Fiódor Dostoievski',         'Alianza Editorial', 1866, 2, 'Clásicos universales'),
  ('1984',                               'George Orwell',              'Debolsillo',        1949, 4, 'Clásicos universales'),
  ('Orgullo y prejuicio',                'Jane Austen',                'Alianza Editorial', 1813, 2, 'Clásicos universales'),
  ('La metamorfosis',                    'Franz Kafka',                'Alianza Editorial', 1915, 3, 'Clásicos universales'),

  -- Programación
  ('Clean Code',                         'Robert C. Martin',           'Prentice Hall',     2008, 3, 'Programación'),
  ('The Pragmatic Programmer',           'Andrew Hunt y David Thomas', 'Addison-Wesley',    1999, 2, 'Programación'),
  ('Effective Java',                     'Joshua Bloch',               'Addison-Wesley',    2018, 2, 'Programación'),
  ('Introduction to Algorithms',         'Thomas H. Cormen et al.',    'MIT Press',         2009, 2, 'Programación'),
  ('Spring in Action',                   'Craig Walls',                'Manning',           2022, 3, 'Programación'),

  -- Bases de datos
  ('Fundamentos de sistemas de bases de datos', 'Ramez Elmasri y Shamkant B. Navathe', 'Pearson', 2007, 3, 'Bases de datos'),
  ('Database System Concepts',           'Abraham Silberschatz, Henry F. Korth y S. Sudarshan', 'McGraw-Hill', 2019, 2, 'Bases de datos'),

  -- Ingeniería de software
  ('Design Patterns',                    'Erich Gamma, Richard Helm, Ralph Johnson y John Vlissides', 'Addison-Wesley', 1994, 2, 'Ingeniería de software'),
  ('Ingeniería del software: un enfoque práctico', 'Roger S. Pressman', 'McGraw-Hill', 2010, 3, 'Ingeniería de software'),
  ('Refactoring',                        'Martin Fowler',              'Addison-Wesley',    2018, 2, 'Ingeniería de software'),

  -- Matemáticas
  ('Cálculo de una variable',            'James Stewart',              'Cengage Learning',  2012, 4, 'Matemáticas'),
  ('Matemáticas discretas y sus aplicaciones', 'Kenneth H. Rosen',     'McGraw-Hill',       2004, 3, 'Matemáticas'),

  -- Historia
  ('Historia de la República del Perú',  'Jorge Basadre',              'El Comercio',       1939, 2, 'Historia'),
  ('Sapiens: de animales a dioses',      'Yuval Noah Harari',          'Debate',            2014, 3, 'Historia');

INSERT INTO libro (titulo, autor, editorial, isbn, anio_publicacion, disponible,
                   ejemplares_totales, ejemplares_disponibles, portada_url, categoria_id)
SELECT t.titulo, t.autor, t.editorial, NULL, t.anio, TRUE,
       t.ejemplares, t.ejemplares, NULL, c.id
FROM tmp_libros t
JOIN categoria c ON c.nombre = t.categoria
WHERE NOT EXISTS (
  SELECT 1 FROM libro l WHERE l.titulo = t.titulo AND l.autor = t.autor
);

DROP TEMPORARY TABLE tmp_libros;

-- Comprobación
SELECT c.nombre AS categoria, COUNT(l.id) AS libros
FROM categoria c LEFT JOIN libro l ON l.categoria_id = c.id
GROUP BY c.nombre ORDER BY c.nombre;
