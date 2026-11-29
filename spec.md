Aplicando SDD y TDD, git flow y https://www.conventionalcommits.org/en/v1.0.0, se quiere implementar y desarrollar una aplicacion android para hacer backups de los almacenamientos externos conectados al dispositivo hacia google drive.

La app ha de ser nativa de android, amigable y sencilla de usar. Configurable: selector de cuenta de google drive, indicar en que carpeta se hará el backup, si se hace con wifi o con datos, backup automatico o manual. 

El uso principal que se le quiere dar es hacer backups de tarjetas SD de cámaras de foto/video, por ejemplo: nikon Z50II, gopro hero 9 black, insta 360 x4, etc por lo que segun el contenido (nombre de carpetas y demás) debe averiguar la procedencia de los ficheros y guardarlos en el drive como: nikon, gopro, insta360, etc
Si no detecta la procedencia, preguntar donde guardar el backup. Permitir customizar el listado de directorios.

Ha de detectar los ficheros que ya se han subido para no volver a subirlos, si detecta que el fichero del almacenamiento externo ha cambiado, preguntará si sobreescribir con opciones de sobreescribir siempre durante este backup, etc como se hace por ejemplo en filezilla.

Ha de mostrar el progreso del bakcup, porcentaje y total de megas o gigas para subir,  velocidad de subida y tiempo estimado, tambien en notificaciones. 

La aplicacion puede funcionar en segundo plano para que no se interrumpa. Ha de tener opcion de abortar backup y controlor error de conexion del almacenamiento externo.

Debe permitir seleccionar si hacer backup de todo o seleccionar carpetas o ficheros.

Permitir un handler robusto de errores y un pequeño log de eventos/errores.

Control de versionado con github, usar este repo --> https://github.com/laralbir/ext2drive
Las apk de las releases de github han de estar firmadas, gestiona el almacen de keys para las firmas.
La aplicacion ha de mostrar la versión y listado de libs de terceros. Todo ha de ser open source. Decidir qué tipo de licencia open source conviene.

Diseña y genera tambien los iconos, spinners, loadings y splash. El diseño UX de la app ha de ser suave y amigable. Te dejo ejemplos de UX templates que me gustan:
https://dribbble.com/shots/24872302-File-Manager-Mobile-App-My-Files
https://sleek.design/templates/file-manager-app
https://dribbble.com/shots/24477865-slothUI-World-s-Laziest-Design-System-File-Management-Mobile
https://www.figma.com/design/cg703gUV4tpJhpkzIy9jHI/File-explorer---Android--Community-?node-id=1-2&t=MIIFkpWRn1mR0sj0-0 (aqui puedes usar el navegador para verlo)
Material (https://m3.material.io/) está bien pero con el uso básico queda muy muy feo, mejóralo con los ejemplos que te he pasado. Que tenga tono oscuro y tono claro. El tamaño de las letras que sea configurable. Para smartphone y tablet.

El dominio de la app será ext2drive.laralnet.com

En /docs guarda toda la documentación tecnica en markdown, usando texto enriquecido, gráficos, diagramas, mermaid, emojis y todos los recursos visuales posibles. Ha de ser clara y sencilla, que lo pueda entender también una personas de negocio y producto.
En /guides guarda las guias de usario, en html, usa capturas de la aplicación, texto enriquecido, recursos visuales, emojis. Claro y sencillo para personas no técnicas, bien explicado sin rodeos ni tecnicismos. Añadir apartado de errores y descargo de responsabilidad.