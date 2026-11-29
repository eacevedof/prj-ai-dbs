-- motor "Ficheros", feature 10: una hoja de calculo (.xlsx, .xls, .ods) da una tabla por hoja, asi que un fichero ya
-- no es una sola fila (sheet_name es '' en los CSV y JSON)
ALTER TABLE `app_files_tables` ADD COLUMN `sheet_name` VARCHAR(255) NOT NULL DEFAULT '';
DROP INDEX IF EXISTS `ux_files_tables_file`;
CREATE UNIQUE INDEX IF NOT EXISTS `ux_files_tables_file_sheet` ON `app_files_tables` (`connection_uuid`, `file_name`, `sheet_name`)
