/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

def myapp = new File(basedir, 'out/myapp')

// the modules keep their directories
assert new File(myapp, 'one/src/main/java/com/mycompany/myapp/First.java').exists()
assert new File(myapp, 'nested/two/src/main/java/com/mycompany/myapp/Second.java').exists()
assert !new File(myapp, 'first').exists()
assert !new File(myapp, 'group').exists()

// and their artifactIds
def slurper = new groovy.xml.XmlSlurper()
def root = slurper.parse(new File(myapp, 'pom.xml'))
assert root.modules.module*.text() == ['one', 'nested']
assert slurper.parse(new File(myapp, 'one/pom.xml')).artifactId.text() == 'first'

def nested = slurper.parse(new File(myapp, 'nested/pom.xml'))
assert nested.artifactId.text() == 'group'
assert nested.parent.artifactId.text() == 'myapp'
assert nested.modules.module*.text() == ['two']

def second = slurper.parse(new File(myapp, 'nested/two/pom.xml'))
assert second.artifactId.text() == 'second'
assert second.parent.artifactId.text() == 'group'
